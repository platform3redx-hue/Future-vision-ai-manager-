package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AttachedAssistantNote
import com.example.model.AttachedNoteKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads attached Notes (Image, PDF, or Text) via zero-permission OpenDocument URIs strictly
 * into RAM with strict MIME and size guardrails for Gemini analysis.
 */
object AssistantNotesHelper {

    private const val MAX_PDF_BYTES = 12L * 1024L * 1024L // 12 MB inline PDF limit
    private const val MAX_TEXT_BYTES = 200_000L // ~200 KB text notes
    private const val MAX_TEXT_CHARS = 35_000

    suspend fun loadNoteFromUri(
        context: Context,
        uri: Uri
    ): Result<AttachedAssistantNote> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty().lowercase()
            val displayName = queryDisplayName(context, uri) ?: "notes"
            val lowerName = displayName.lowercase()

            when {
                mimeType.startsWith("image/") ||
                    lowerName.endsWith(".jpg") ||
                    lowerName.endsWith(".jpeg") ||
                    lowerName.endsWith(".png") ||
                    lowerName.endsWith(".webp") -> {
                    val compressed = ImageCompressionHelper.loadQuizSourceImage(context, uri)
                        .getOrElse { return@withContext Result.failure(it) }
                    Result.success(
                        AttachedAssistantNote(
                            kind = AttachedNoteKind.IMAGE,
                            displayName = compressed.displayName,
                            mimeType = compressed.mimeType,
                            bytes = compressed.imageBytes
                        )
                    )
                }

                mimeType == "application/pdf" || lowerName.endsWith(".pdf") -> {
                    val bytes = readBytesLimited(resolver, uri, MAX_PDF_BYTES)
                        .getOrElse { return@withContext Result.failure(it) }
                    if (bytes.isEmpty()) {
                        return@withContext Result.failure(IllegalArgumentException("Selected PDF file is empty."))
                    }
                    Result.success(
                        AttachedAssistantNote(
                            kind = AttachedNoteKind.PDF,
                            displayName = displayName,
                            mimeType = "application/pdf",
                            bytes = bytes
                        )
                    )
                }

                mimeType.startsWith("text/") ||
                    lowerName.endsWith(".txt") ||
                    lowerName.endsWith(".md") ||
                    lowerName.endsWith(".csv") -> {
                    val bytes = readBytesLimited(resolver, uri, MAX_TEXT_BYTES)
                        .getOrElse { return@withContext Result.failure(it) }
                    val text = bytes.toString(Charsets.UTF_8).trim().take(MAX_TEXT_CHARS)
                    if (text.isBlank()) {
                        return@withContext Result.failure(IllegalArgumentException("Selected text note is empty."))
                    }
                    Result.success(
                        AttachedAssistantNote(
                            kind = AttachedNoteKind.TEXT,
                            displayName = displayName,
                            mimeType = "text/plain",
                            textContent = text
                        )
                    )
                }

                else -> Result.failure(
                    IllegalArgumentException("Unsupported notes file. Please pick an Image (JPEG/PNG/WebP), PDF, or Text (.txt/.md) file.")
                )
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    e.localizedMessage ?: "Could not read attached notes file."
                )
            )
        }
    }

    private fun readBytesLimited(
        resolver: android.content.ContentResolver,
        uri: Uri,
        maxBytes: Long
    ): Result<ByteArray> {
        val stream = resolver.openInputStream(uri)
            ?: return Result.failure(IllegalStateException("Unable to open the selected file."))
        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    return Result.failure(
                        IllegalArgumentException(
                            "File is too large for inline AI reading (max ${maxBytes / (1024 * 1024)} MB)."
                        )
                    )
                }
                out.write(buffer, 0, read)
            }
            Result.success(out.toByteArray())
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }
}
