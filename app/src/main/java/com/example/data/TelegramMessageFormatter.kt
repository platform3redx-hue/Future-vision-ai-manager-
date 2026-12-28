package com.example.data

import com.example.model.McqItem

data class FormattedMessageChunk(
    val htmlText: String,
    val plainText: String,
    val itemIndices: List<Int>
)

/**
 * Pure-Kotlin Telegram message formatter and chunker respecting Telegram's 4,096-character limit.
 * Produces paired HTML + plain-text versions so Telegram entity parse errors cleanly fall back
 * to plain text without dropping questions or failing the broadcast.
 */
object TelegramMessageFormatter {

    const val TELEGRAM_MESSAGE_LIMIT = 4096
    private const val SAFE_CHUNK_BUDGET = 3950

    fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    fun formatQuizAsMessageChunks(
        topicTitle: String,
        items: List<McqItem>
    ): List<FormattedMessageChunk> {
        if (items.isEmpty()) return emptyList()

        val cleanTitle = topicTitle.trim().ifBlank { "MCQ Quiz" }
        val headerHtml = "<b>📚 ${escapeHtml(cleanTitle)}</b>\n<i>(${items.size} Question(s))</i>\n\n"
        val headerPlain = "📚 $cleanTitle\n(${items.size} Question(s))\n\n"

        val chunks = mutableListOf<FormattedMessageChunk>()
        val htmlBuf = StringBuilder(headerHtml)
        val plainBuf = StringBuilder(headerPlain)
        val currentIndices = mutableListOf<Int>()

        items.forEachIndexed { idx, item ->
            val blockHtml = formatSingleMcqHtml(idx, item)
            val blockPlain = formatSingleMcqPlain(idx, item)

            val wouldExceed = currentIndices.isNotEmpty() &&
                (htmlBuf.length + blockHtml.length > SAFE_CHUNK_BUDGET ||
                    plainBuf.length + blockPlain.length > SAFE_CHUNK_BUDGET)

            if (wouldExceed) {
                chunks.add(
                    FormattedMessageChunk(
                        htmlText = htmlBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                        plainText = plainBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                        itemIndices = currentIndices.toList()
                    )
                )
                htmlBuf.clear()
                plainBuf.clear()
                currentIndices.clear()
                val contHeader = "(Continued — ${chunks.size + 1})\n\n"
                htmlBuf.append("<i>${escapeHtml(contHeader.trim())}</i>\n\n")
                plainBuf.append(contHeader)
            }

            htmlBuf.append(blockHtml)
            plainBuf.append(blockPlain)
            currentIndices.add(idx)
        }

        if (currentIndices.isNotEmpty()) {
            chunks.add(
                FormattedMessageChunk(
                    htmlText = htmlBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                    plainText = plainBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                    itemIndices = currentIndices.toList()
                )
            )
        }

        return chunks
    }

    fun formatAnswerKeyChunks(
        topicTitle: String,
        items: List<McqItem>
    ): List<FormattedMessageChunk> {
        if (items.isEmpty()) return emptyList()

        val cleanTitle = topicTitle.trim().ifBlank { "MCQ Quiz" }
        val headerHtml = "<b>✅ Answer Key — ${escapeHtml(cleanTitle)}</b>\n\n"
        val headerPlain = "✅ Answer Key — $cleanTitle\n\n"

        val chunks = mutableListOf<FormattedMessageChunk>()
        val htmlBuf = StringBuilder(headerHtml)
        val plainBuf = StringBuilder(headerPlain)
        val currentIndices = mutableListOf<Int>()

        items.forEachIndexed { idx, item ->
            val letter = if (item.correctOptionIndex in 0..25) ('A' + item.correctOptionIndex) else 'A'
            val ansText = item.options.getOrNull(item.correctOptionIndex).orEmpty().trim()
            val exp = item.explanation.trim()
            val lineHtml = buildString {
                append("<b>").append(idx + 1).append(".</b> ")
                append("<b>").append(letter).append(")</b> ").append(escapeHtml(ansText))
                if (exp.isNotBlank()) {
                    append("\n<i>— ").append(escapeHtml(exp)).append("</i>")
                }
                append("\n\n")
            }
            val linePlain = buildString {
                append(idx + 1).append(". ")
                append(letter).append(") ").append(ansText)
                if (exp.isNotBlank()) {
                    append("\n— ").append(exp)
                }
                append("\n\n")
            }

            if (currentIndices.isNotEmpty() &&
                (htmlBuf.length + lineHtml.length > SAFE_CHUNK_BUDGET ||
                    plainBuf.length + linePlain.length > SAFE_CHUNK_BUDGET)
            ) {
                chunks.add(
                    FormattedMessageChunk(
                        htmlText = htmlBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                        plainText = plainBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                        itemIndices = currentIndices.toList()
                    )
                )
                htmlBuf.clear()
                plainBuf.clear()
                currentIndices.clear()
            }

            htmlBuf.append(lineHtml)
            plainBuf.append(linePlain)
            currentIndices.add(idx)
        }

        if (currentIndices.isNotEmpty()) {
            chunks.add(
                FormattedMessageChunk(
                    htmlText = htmlBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                    plainText = plainBuf.toString().trim().take(TELEGRAM_MESSAGE_LIMIT),
                    itemIndices = currentIndices.toList()
                )
            )
        }

        return chunks
    }

    fun splitPlainTextChunks(text: String, maxLen: Int = TELEGRAM_MESSAGE_LIMIT): List<String> {
        val clean = text.trim()
        if (clean.length <= maxLen) return listOf(clean)
        val chunks = mutableListOf<String>()
        var remaining = clean
        while (remaining.length > maxLen) {
            val window = remaining.take(maxLen)
            val splitAt = window.lastIndexOf("\n\n")
                .takeIf { it > maxLen / 2 }
                ?: window.lastIndexOf('\n').takeIf { it > maxLen / 2 }
                ?: window.lastIndexOf(' ').takeIf { it > maxLen / 2 }
                ?: maxLen
            chunks.add(remaining.substring(0, splitAt).trim())
            remaining = remaining.substring(splitAt).trim()
        }
        if (remaining.isNotBlank()) chunks.add(remaining)
        return chunks
    }

    private fun formatSingleMcqHtml(idx: Int, item: McqItem): String = buildString {
        val cleanQ = McqJsonParser.stripLeadingNumber(item.question)
        append("<b>Q").append(idx + 1).append(".</b> ").append(escapeHtml(cleanQ)).append('\n')
        item.options.forEachIndexed { optIdx, optText ->
            val letter = ('A' + optIdx)
            append(letter).append(") ").append(escapeHtml(optText.trim())).append('\n')
        }
        val ansLetter = if (item.correctOptionIndex in item.options.indices) ('A' + item.correctOptionIndex) else 'A'
        append("<i>Ans: </i><tg-spoiler><b>").append(ansLetter).append("</b>")
        if (item.explanation.isNotBlank()) {
            append(" — ").append(escapeHtml(item.explanation.trim()))
        }
        append("</tg-spoiler>\n\n")
    }

    private fun formatSingleMcqPlain(idx: Int, item: McqItem): String = buildString {
        val cleanQ = McqJsonParser.stripLeadingNumber(item.question)
        append("Q").append(idx + 1).append(". ").append(cleanQ).append('\n')
        item.options.forEachIndexed { optIdx, optText ->
            val letter = ('A' + optIdx)
            append(letter).append(") ").append(optText.trim()).append('\n')
        }
        val ansLetter = if (item.correctOptionIndex in item.options.indices) ('A' + item.correctOptionIndex) else 'A'
        append("Ans: ").append(ansLetter)
        if (item.explanation.isNotBlank()) {
            append(" — ").append(item.explanation.trim())
        }
        append("\n\n")
    }
}
