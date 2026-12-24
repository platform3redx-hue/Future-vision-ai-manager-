package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.QuizSourceImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Safely reads an image from a zero-permission Android Photo Picker URI directly into RAM,
 * downscaling oversized photos so multimodal AI Vision calls stay fast and avoid OOM errors.
 * Never persists any file to disk or cache.
 */
object ImageCompressionHelper {

    private const val MAX_EDGE_PX = 1600
    private const val MAX_RAW_PNG_BYTES = 1_500_000
    private const val JPEG_QUALITY = 85

    suspend fun loadQuizSourceImage(
        context: Context,
        uri: Uri
    ): Result<QuizSourceImage> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)?.lowercase().orEmpty()
            if (detectedMime.isNotBlank() &&
                detectedMime !in setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
            ) {
                return@withContext Result.failure(
                    IllegalArgumentException("Please select a JPEG, PNG, or WebP image.")
                )
            }

            val displayName = queryDisplayName(context, uri) ?: "quiz_source.jpg"
            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(
                    IllegalStateException("Unable to read the selected image.")
                )
            if (rawBytes.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("The selected image file is empty.")
                )
            }

            // Inspect dimensions without allocating full pixel buffer
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            val width = boundsOpts.outWidth
            val height = boundsOpts.outHeight
            if (width <= 0 || height <= 0) {
                return@withContext Result.failure(
                    IllegalArgumentException("Could not decode the selected image. Choose a valid JPEG or PNG.")
                )
            }

            val maxDim = max(width, height)
            val isPng = detectedMime == "image/png"
            if (isPng && maxDim <= MAX_EDGE_PX && rawBytes.size <= MAX_RAW_PNG_BYTES) {
                return@withContext Result.success(
                    QuizSourceImage(
                        imageBytes = rawBytes,
                        mimeType = "image/png",
                        displayName = displayName
                    )
                )
            }

            var sampleSize = 1
            while ((maxDim / sampleSize) > MAX_EDGE_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@withContext Result.failure(
                    IllegalStateException("Unable to process the selected image.")
                )

            val scaledBitmap = scaleDownIfNeeded(decoded, MAX_EDGE_PX)
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, outputStream)
            val compressed = outputStream.toByteArray()

            if (scaledBitmap !== decoded) {
                scaledBitmap.recycle()
            }
            decoded.recycle()

            Result.success(
                QuizSourceImage(
                    imageBytes = compressed,
                    mimeType = "image/jpeg",
                    displayName = displayName
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Failed to load selected image.")
            )
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val targetWidth = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
