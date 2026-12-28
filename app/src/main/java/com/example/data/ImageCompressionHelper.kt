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
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Safely reads images from zero-permission Android Photo Picker or OpenMultipleDocuments URIs
 * directly into RAM using two-pass streaming bounds decoding + EXIF rotation + downscaling
 * to max 1600px JPEG. Avoids holding raw 50MP phone camera buffers in memory so unlimited
 * photo batches stay fast and crash-free. Never persists any file to disk or cache.
 */
object ImageCompressionHelper {

    const val MAX_EDGE_PX = 1600
    private const val JPEG_QUALITY = 82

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
