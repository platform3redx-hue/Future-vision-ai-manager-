package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.GalleryMediaKind
import com.example.model.SelectedGalleryMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Validates and inspects Photos & Videos picked via the zero-permission Android Photo Picker
 * against Telegram Bot API standard upload limits (10 MB for photos, 50 MB for videos).
 * Never requests broad storage permissions and never copies media to app disk cache.
 */
object GalleryMediaHelper {

    suspend fun inspectAndValidate(
        context: Context,
        uri: Uri
    ): Result<SelectedGalleryMedia> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val rawMime = resolver.getType(uri)?.lowercase()?.trim().orEmpty()
            val (displayName, reportedSize) = queryNameAndSize(context, uri)

            val resolvedMime = when {
                rawMime.isNotBlank() -> rawMime
                displayName.endsWith(".png", true) -> "image/png"
                displayName.endsWith(".webp", true) -> "image/webp"
                displayName.endsWith(".mov", true) -> "video/quicktime"
                displayName.endsWith(".webm", true) -> "video/webm"
                displayName.endsWith(".mp4", true) -> "video/mp4"
                else -> "image/jpeg"
            }

            val kind = when {
                resolvedMime in SelectedGalleryMedia.ALLOWED_PHOTO_MIMES -> GalleryMediaKind.PHOTO
                resolvedMime in SelectedGalleryMedia.ALLOWED_VIDEO_MIMES -> GalleryMediaKind.VIDEO
                else -> return@withContext Result.failure(
                    IllegalArgumentException(
                        "Unsupported file type (${resolvedMime.ifBlank { "unknown" }}). Choose JPEG, PNG, WebP photo or MP4, MOV, WebM video."
                    )
                )
            }

            val effectiveSize = if (reportedSize > 0L) {
                reportedSize
            } else {
                // Fallback stream measurement if ContentResolver omits DISPLAY size
                measureSize(context, uri)
            }

            if (effectiveSize <= 0L) {
                return@withContext Result.failure(
                    IllegalStateException("Selected ${kind.label.lowercase()} appears empty or unreadable.")
                )
            }

            if (effectiveSize > kind.maxBytes) {
                val actualFormatted = SelectedGalleryMedia.formatFileSize(effectiveSize)
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "${kind.label} is too large ($actualFormatted). Telegram Bot API standard limit is ${kind.maxLabel} for ${kind.label.lowercase()}s."
                    )
                )
            }

            Result.success(
                SelectedGalleryMedia(
                    uriString = uri.toString(),
                    displayName = displayName.ifBlank { "gallery_${kind.label.lowercase()}" },
                    mimeType = if (resolvedMime == "image/jpg") "image/jpeg" else resolvedMime,
                    sizeBytes = effectiveSize,
                    kind = kind
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Failed to inspect selected media.")
            )
        }
    }

    private fun queryNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = ""
        var size = -1L
        try {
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
                    if (nameIdx >= 0) {
                        name = cursor.getString(nameIdx).orEmpty()
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
            // Leave defaults
        }
        return name to size
    }

    private fun measureSize(context: Context, uri: Uri): Long {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                val len = afd.length
                if (len >= 0L) len else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }
}
