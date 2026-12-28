package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.QuizSourceImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.max

data class CompressedBatchResult(
    val images: List<QuizSourceImage>,
    val failedCount: Int,
    val totalOriginalBytes: Long,
    val totalCompressedBytes: Long,
    val elapsedMs: Long
) {
    val summaryBadge: String
        get() = ImageCompressionHelper.formatCompressionBadge(
            count = images.size,
            originalBytes = totalOriginalBytes,
            compressedBytes = totalCompressedBytes,
            elapsedMs = elapsedMs
        )
}

/**
 * Safely reads images from zero-permission Android Photo Picker or OpenMultipleDocuments URIs
 * directly into RAM using two-pass streaming bounds decoding + EXIF rotation + fast parallel
 * downscaling to max 1100px JPEG (q72). Cuts ~5 MB camera photos to ~120 KB in milliseconds
 * without losing OCR readability or holding full 50MP buffers in memory.
 */
object ImageCompressionHelper {

    const val MAX_EDGE_PX = 1100
    const val JPEG_QUALITY = 72
    const val PARALLEL_DECODE_CONCURRENCY = 4

    fun formatCompressionBadge(
        count: Int,
        originalBytes: Long,
        compressedBytes: Long,
        elapsedMs: Long
    ): String {
        val photoLabel = if (count == 1) "1 photo" else "$count photos"
        val fromText = formatCompactBytes(originalBytes)
        val toText = formatCompactBytes(compressedBytes)
        val sec = (elapsedMs.coerceAtLeast(10L) / 1000.0)
        val timeText = String.format(Locale.US, "%.1fs", sec)
        return "Compressed $photoLabel ($fromText → $toText) in $timeText"
    }

    private fun formatCompactBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }

    suspend fun loadQuizSourceImagesParallel(
        context: Context,
        uris: List<Uri>,
        maxConcurrency: Int = PARALLEL_DECODE_CONCURRENCY
    ): CompressedBatchResult = coroutineScope {
        val startedMs = System.currentTimeMillis()
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 6))
        val results = uris.mapIndexed { idx, uri ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    idx to loadQuizSourceImage(context, uri)
                }
            }
        }.awaitAll().sortedBy { it.first }

        val loaded = mutableListOf<QuizSourceImage>()
        var failed = 0
        var totalOriginal = 0L
        var totalCompressed = 0L
        results.forEach { (_, result) ->
            result.onSuccess { img ->
                loaded.add(img)
                totalOriginal += img.originalSizeBytes.coerceAtLeast(img.imageBytes.size.toLong())
                totalCompressed += img.imageBytes.size.toLong()
            }.onFailure {
                failed++
            }
        }
        val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
        CompressedBatchResult(
            images = loaded,
            failedCount = failed,
            totalOriginalBytes = totalOriginal,
            totalCompressedBytes = totalCompressed,
            elapsedMs = elapsedMs
        )
    }

    suspend fun loadQuizSourceImage(
        context: Context,
        uri: Uri
    ): Result<QuizSourceImage> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)?.lowercase().orEmpty()
            if (detectedMime.isNotBlank() &&
                !detectedMime.startsWith("image/")
            ) {
                return@withContext Result.failure(
                    IllegalArgumentException("Please select a valid image file (JPEG, PNG, or WebP).")
                )
            }

            val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)
            val safeName = displayName ?: "notes_photo.jpg"

            // Pass 1: decode image bounds only without allocating pixel buffer or full raw byte array
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: return@withContext Result.failure(
                IllegalStateException("Unable to open the selected image.")
            )

            val width = boundsOpts.outWidth
            val height = boundsOpts.outHeight
            if (width <= 0 || height <= 0) {
                return@withContext Result.failure(
                    IllegalArgumentException("Could not decode '$safeName'. Choose a valid JPEG, PNG, or WebP photo.")
                )
            }

            // Compute optimal power-of-2 subsampling factor before allocating pixel memory
            val maxDim = max(width, height)
            var sampleSize = 1
            while ((maxDim / sampleSize) > MAX_EDGE_PX * 2) {
                sampleSize *= 2
            }

            // Pass 2: decode downsampled bitmap directly from stream
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(
                IllegalStateException("Unable to decode '$safeName'.")
            )

            // Apply EXIF rotation so sideways phone camera notes photos are OCR'd upright
            val rotationDegrees = readExifRotationDegrees(context, uri)
            val rotated = if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                val r = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (r !== decoded) decoded.recycle()
                r
            } else {
                decoded
            }

            val scaledBitmap = scaleDownIfNeeded(rotated, MAX_EDGE_PX)
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, outputStream)
            val compressed = outputStream.toByteArray()

            if (scaledBitmap !== rotated) {
                scaledBitmap.recycle()
            }
            rotated.recycle()

            if (compressed.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Compressed image for '$safeName' is empty.")
                )
            }

            Result.success(
                QuizSourceImage(
                    imageBytes = compressed,
                    mimeType = "image/jpeg",
                    displayName = safeName,
                    originalSizeBytes = if (reportedSize > 0L) reportedSize else compressed.size.toLong()
                )
            )
        } catch (oom: OutOfMemoryError) {
            Result.failure(
                IllegalStateException("Low memory while compressing photo. Try selecting smaller batches.")
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Failed to load selected image.")
            )
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Int = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (_: Exception) {
        0
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val targetWidth = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String?, Long> {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } else null
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    name to size
                } else {
                    null to 0L
                }
            } ?: (null to 0L)
        } catch (_: Exception) {
            null to 0L
        }
    }
}
