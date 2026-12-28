package com.example.data

import com.example.model.McqItem
import com.example.model.QuizDraft
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

/**
 * Pure-Kotlin resilient MCQ JSON parser, repairer, deduplicator, and Telegram-limit sanitizer.
 * Uses Moshi (no Android org.json dependency) so all edge cases are directly unit-testable.
 * Ensures malformed, fenced, truncated, or slightly non-standard LLM output never crashes the Quiz builder.
 */
object McqJsonParser {

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val listAdapter = moshi.adapter<List<Any?>>(
        Types.newParameterizedType(List::class.java, Any::class.java)
    )

    private val CODE_FENCE_REGEX = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```")
    private val TRAILING_COMMA_REGEX = Regex(",\\s*([}\\]])")
    private val LEADING_NUMBER_REGEX = Regex("^\\s*(?:Q(?:uestion)?\\.?\\s*)?\\d+\\s*[.):\\-]\\s*", RegexOption.IGNORE_CASE)
    private val LEADING_OPTION_LABEL_REGEX = Regex("^\\s*\\(?[A-Ja-j]\\s*[.):\\-]\\s*")
    private val NON_ALNUM_SPACE_REGEX = Regex("[^a-z0-9\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val QUESTION_BLOCK_SPLIT_REGEX = Regex("(?m)^\\s*(?:Q(?:uestion)?\\.?\\s*)?\\d+\\s*[.):\\-]\\s*")
    private val OPTION_LINE_REGEX = Regex("^\\s*\\(?([A-Ja-j])\\s*[.):\\-]\\s*(.+)$")
    private val ANSWER_LINE_REGEX = Regex("(?i)^\\s*(?:ans(?:wer)?|correct(?:\\s+option|\\s+answer)?)\\s*[:\\-]?\\s*(.+)$")
    private val EXPLANATION_LINE_REGEX = Regex("(?i)^\\s*(?:explanation|reason|note|solution)\\s*[:\\-]\\s*(.+)$")

    fun parseQuizDraft(
        rawResponse: String,
        fallbackTitle: String
    ): QuizDraft {
        val trimmed = rawResponse.trim()
        if (trimmed.isBlank()) {
            throw IllegalStateException("AI returned an empty MCQ response.")
        }

        // Strategy 1: Strict / repaired JSON parsing
        val candidates = buildJsonCandidates(trimmed)
        for (candidate in candidates) {
            val repaired = repairCommonJsonIssues(candidate)
            val fromMap = tryParseObject(repaired, fallbackTitle)
            if (fromMap != null && fromMap.items.isNotEmpty()) {
                return fromMap
            }
            val fromArray = tryParseArray(repaired, fallbackTitle)
            if (fromArray != null && fromArray.items.isNotEmpty()) {
                return fromArray
            }
        }

        // Strategy 2: Salvage individual complete JSON item objects from truncated stream
        val salvaged = salvageItemObjects(trimmed)
        if (salvaged.isNotEmpty()) {
            return QuizDraft(
                topicTitle = fallbackTitle.ifBlank { "Notes Quiz" },
                items = deduplicateMcqItems(salvaged),
                extractedConcepts = extractStringField(trimmed, "extractedConcepts")
                    .ifBlank { extractStringField(trimmed, "c") }
            )
        }

        // Strategy 3: Plain-text Q/A block fallback extraction
        val fromText = extractFromPlainText(trimmed)
        if (fromText.isNotEmpty()) {
            return QuizDraft(
                topicTitle = fallbackTitle.ifBlank { "Notes Quiz" },
                items = deduplicateMcqItems(fromText),
                extractedConcepts = ""
            )
        }

        throw IllegalStateException("AI returned malformed MCQ output. Please retry this batch.")
    }

    /**
     * Merges multiple MCQ batches cleanly, deduplicating overlapping questions
     * and optionally clamping to a requested maximum count while keeping numbering clean.
     */
    fun mergeAndDeduplicate(
        drafts: List<QuizDraft>,
        fallbackTitle: String,
        numberWise: Boolean = true,
        maxTotal: Int? = null
    ): QuizDraft {
        val allItems = drafts.flatMap { it.items }
        val deduped = deduplicateMcqItems(allItems)
        val limited = if (maxTotal != null && maxTotal > 0 && deduped.size > maxTotal) {
            deduped.take(maxTotal)
        } else {
            deduped
        }
        val finalItems = if (numberWise) {
            renumberQuestions(limited)
        } else {
            limited
        }
        val combinedConcepts = drafts
            .map { it.extractedConcepts.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")
            .take(600)
        val title = drafts
            .map { it.topicTitle.trim() }
            .firstOrNull { it.isNotBlank() && !it.equals("Notes Quiz", ignoreCase = true) }
            ?: fallbackTitle.ifBlank { "Notes Quiz" }

        return QuizDraft(
            topicTitle = title,
            items = finalItems,
            extractedConcepts = combinedConcepts
        )
    }

    fun deduplicateMcqItems(items: List<McqItem>): List<McqItem> {
        val seenKeys = mutableSetOf<String>()
        val result = mutableListOf<McqItem>()
        for (rawItem in items) {
            val sanitized = sanitizeForTelegramPoll(rawItem) ?: continue
            val key = normalizeQuestionFingerprint(sanitized.question)
            if (key.isNotBlank() && seenKeys.add(key)) {
                result.add(sanitized)
            }
        }
        return result
    }

    fun renumberQuestions(items: List<McqItem>): List<McqItem> = items.mapIndexed { index, item ->
        val prefix = "${index + 1}. "
        val stripped = stripLeadingNumber(item.question)
        val maxBodyLen = (300 - prefix.length).coerceAtLeast(1)
        val cleanBody = truncateSmartly(stripped, maxBodyLen)
        item.copy(question = "$prefix$cleanBody")
    }

    fun stripLeadingNumber(question: String): String =
        question.trim().replace(LEADING_NUMBER_REGEX, "").trim()

    fun normalizeQuestionFingerprint(question: String): String =
        stripLeadingNumber(question)
            .lowercase()
            .replace(NON_ALNUM_SPACE_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    /**
     * Enforces Telegram native Quiz Poll hard limits cleanly so sendPoll never fails validation:
     * - Question: 1..300 chars
     * - Options: 2..10 distinct non-blank items, each 1..100 chars
     * - Explanation: <= 200 chars
     * - correctOptionIndex: strictly within options.indices
     */
    fun sanitizeForTelegramPoll(item: McqItem): McqItem? {
        val cleanQuestion = truncateSmartly(item.question.replace(MULTI_SPACE_REGEX, " ").trim(), 300)
        if (cleanQuestion.isBlank()) return null

        val rawOpts = item.options.mapIndexed { idx, opt ->
            idx to truncateSmartly(opt.replace(MULTI_SPACE_REGEX, " ").trim(), 100)
        }.filter { it.second.isNotBlank() }

        // Deduplicate identical options (Telegram rejects duplicate poll option texts)
        val seenOpt = mutableSetOf<String>()
        val dedupedOpts = mutableListOf<Pair<Int, String>>()
        for (pair in rawOpts) {
            val lower = pair.second.lowercase()
            if (seenOpt.add(lower)) {
                dedupedOpts.add(pair)
            }
            if (dedupedOpts.size >= 10) break
        }
        if (dedupedOpts.size < 2) return null

        val mappedCorrect = dedupedOpts.indexOfFirst { it.first == item.correctOptionIndex }
            .takeIf { it >= 0 } ?: 0
        val cleanExplanation = truncateSmartly(item.explanation.replace(MULTI_SPACE_REGEX, " ").trim(), 200)

        return McqItem(
            question = cleanQuestion,
            options = dedupedOpts.map { it.second },
            correctOptionIndex = mappedCorrect,
            explanation = cleanExplanation
        )
    }

    fun truncateSmartly(text: String, maxLen: Int): String {
        val trimmed = text.trim()
        if (trimmed.length <= maxLen) return trimmed
        if (maxLen <= 3) return trimmed.take(maxLen)
        val slice = trimmed.take(maxLen - 1)
        val lastSpace = slice.lastIndexOf(' ')
        return if (lastSpace > maxLen / 2) {
            slice.substring(0, lastSpace).trimEnd(',', ';', ':', ' ') + "…"
        } else {
            slice.trimEnd() + "…"
        }
    }

    private fun buildJsonCandidates(raw: String): List<String> {
        val list = mutableListOf<String>()
        list.add(raw)
        CODE_FENCE_REGEX.findAll(raw).forEach { match ->
            val inner = match.groupValues[1].trim()
            if (inner.isNotBlank()) list.add(inner)
        }
        val firstBrace = raw.indexOf('{')
        val lastBrace = raw.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            list.add(raw.substring(firstBrace, lastBrace + 1))
        }
        val firstBracket = raw.indexOf('[')
        val lastBracket = raw.lastIndexOf(']')
        if (firstBracket >= 0 && lastBracket > firstBracket) {
            list.add(raw.substring(firstBracket, lastBracket + 1))
        }
        return list.distinct()
    }

    internal fun repairCommonJsonIssues(input: String): String {
        var s = input
            .replace('\u2018', '\'')
            .replace('\u2019', '\'')
            .trim()
        // Escape control chars and inner smart quotes context-sensitively
        s = escapeControlCharsInsideStrings(s)
        // Remove trailing commas before closing } or ]
        s = TRAILING_COMMA_REGEX.replace(s, "$1")
        return s
    }

    private fun escapeControlCharsInsideStrings(input: String): String {
        val sb = StringBuilder(input.length + 16)
        var inString = false
        var openedBySmartQuote = false
        var escaped = false
        for (ch in input) {
            when {
                escaped -> {
                    sb.append(ch)
                    escaped = false
                }
                ch == '\\' && inString -> {
                    sb.append(ch)
                    escaped = true
                }
                ch == '"' -> {
                    if (!inString) {
                        sb.append(ch)
                        inString = true
                        openedBySmartQuote = false
                    } else if (!openedBySmartQuote) {
                        sb.append(ch)
                        inString = false
                    } else {
                        sb.append("\\\"")
                    }
                }
                inString && openedBySmartQuote && ch == '\u201D' -> {
                    sb.append('"')
                    inString = false
                    openedBySmartQuote = false
                }
                inString && (ch == '\u201C' || ch == '\u201D') -> sb.append("\\\"")
                !inString && (ch == '\u201C' || ch == '\u201D') -> {
                    sb.append('"')
                    inString = true
                    openedBySmartQuote = true
                }
                inString && ch == '\n' -> sb.append("\\n")
                inString && ch == '\r' -> sb.append("\\r")
                inString && ch == '\t' -> sb.append("\\t")
                inString && ch.code < 0x20 -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun tryParseObject(json: String, fallbackTitle: String): QuizDraft? = try {
        val map = mapAdapter.fromJson(json) ?: return null
        val topicTitle = (map["topicTitle"] as? String)
            ?: (map["t"] as? String)
            ?: (map["topic"] as? String)
            ?: (map["title"] as? String)
            ?: fallbackTitle
        val extractedConcepts = (map["extractedConcepts"] as? String)
            ?: (map["c"] as? String)
            ?: (map["concepts"] as? String)
            ?: ""
        val rawQuestions = (map["questions"] as? List<*>)
            ?: (map["items"] as? List<*>)
            ?: (map["mcqs"] as? List<*>)
            ?: (map["quiz"] as? List<*>)
            ?: emptyList<Any?>()
        val parsedItems = rawQuestions.mapNotNull { parseItemAny(it) }
        val deduped = deduplicateMcqItems(parsedItems)
        if (deduped.isEmpty()) return null
        QuizDraft(
            topicTitle = topicTitle.trim().ifBlank { "Notes Quiz" },
            items = deduped,
            extractedConcepts = extractedConcepts.trim()
        )
    } catch (_: Exception) {
        null
    }

    private fun tryParseArray(json: String, fallbackTitle: String): QuizDraft? = try {
        val arr = listAdapter.fromJson(json) ?: return null
        val parsedItems = arr.mapNotNull { parseItemAny(it) }
        val deduped = deduplicateMcqItems(parsedItems)
        if (deduped.isEmpty()) return null
        QuizDraft(
            topicTitle = fallbackTitle.trim().ifBlank { "Notes Quiz" },
            items = deduped,
            extractedConcepts = ""
        )
    } catch (_: Exception) {
        null
    }

    private fun parseItemAny(raw: Any?): McqItem? {
        val obj = raw as? Map<*, *> ?: return null
        val question = (obj["question"] as? String)
            ?: (obj["stem"] as? String)
            ?: (obj["q"] as? String)
            ?: return null
        val rawOpts = (obj["options"] as? List<*>)
            ?: (obj["o"] as? List<*>)
            ?: (obj["choices"] as? List<*>)
            ?: return null
        val options = rawOpts.mapNotNull { opt ->
            when (opt) {
                is String -> opt.trim().replace(LEADING_OPTION_LABEL_REGEX, "").ifBlank { opt.trim() }
                is Map<*, *> -> (opt["text"] as? String)?.trim()
                else -> opt?.toString()?.trim()
            }
        }.filter { it.isNotBlank() }
        if (options.size < 2) return null

        val rawCorrect = obj["correctOptionIndex"]
            ?: obj["a"]
            ?: obj["correct_option_index"]
            ?: obj["correctOptionId"]
            ?: obj["correct_option_id"]
            ?: obj["answerIndex"]
            ?: obj["answer"]
        val correctIndex = resolveCorrectIndex(rawCorrect, options)
        val explanation = ((obj["explanation"] as? String)
            ?: (obj["e"] as? String)
            ?: (obj["reason"] as? String)
            ?: (obj["solution"] as? String)
            ?: "").trim()

        return sanitizeForTelegramPoll(
            McqItem(
                question = question.trim(),
                options = options,
                correctOptionIndex = correctIndex,
                explanation = explanation
            )
        )
    }

    private fun resolveCorrectIndex(raw: Any?, options: List<String>): Int {
        return when (raw) {
            is Number -> raw.toInt().takeIf { it in options.indices } ?: 0
            is String -> {
                val cleaned = raw.trim()
                val asInt = cleaned.toIntOrNull()
                if (asInt != null && asInt in options.indices) {
                    asInt
                } else if (cleaned.length == 1 && cleaned[0].uppercaseChar() in 'A'..'J') {
                    val letterIdx = cleaned[0].uppercaseChar() - 'A'
                    letterIdx.takeIf { it in options.indices } ?: 0
                } else {
                    val matchIdx = options.indexOfFirst { it.equals(cleaned, ignoreCase = true) }
                    if (matchIdx >= 0) matchIdx else 0
                }
            }
            else -> 0
        }
    }

    /**
     * Walks the raw string looking for balanced `{ ... }` objects containing "question" and "options"
     * so truncated JSON arrays still yield every completed MCQ item.
     */
    private fun salvageItemObjects(raw: String): List<McqItem> {
        val results = mutableListOf<McqItem>()
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '{') {
                var depth = 0
                var inStr = false
                var escaped = false
                var endIdx = -1
                for (j in i until raw.length) {
                    val ch = raw[j]
                    when {
                        escaped -> escaped = false
                        ch == '\\' && inStr -> escaped = true
                        ch == '"' -> inStr = !inStr
                        !inStr && ch == '{' -> depth++
                        !inStr && ch == '}' -> {
                            depth--
                            if (depth == 0) {
                                endIdx = j
                                break
                            }
                        }
                    }
                }
                if (endIdx > i) {
                    val snippet = repairCommonJsonIssues(raw.substring(i, endIdx + 1))
                    val hasFullKeys = snippet.contains("\"question\"") && snippet.contains("\"options\"")
                    val hasCompactKeys = snippet.contains("\"q\"") && snippet.contains("\"o\"")
                    if (hasFullKeys || hasCompactKeys) {
                        val parsed = runCatching {
                            parseItemAny(mapAdapter.fromJson(snippet))
                        }.getOrNull()
                        if (parsed != null) {
                            results.add(parsed)
                            i = endIdx + 1
                            continue
                        }
                    }
                }
            }
            i++
        }
        return results
    }

    private fun extractStringField(raw: String, fieldName: String): String {
        val regex = Regex(""""$fieldName"\s*:\s*"((?:\\.|[^"\\])*)"""")
        return regex.find(raw)?.groupValues?.getOrNull(1)
            ?.replace("\\n", " ")
            ?.replace("\\\"", "\"")
            ?.trim()
            .orEmpty()
    }

    private fun extractFromPlainText(raw: String): List<McqItem> {
        val blocks = raw.split(QUESTION_BLOCK_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val items = mutableListOf<McqItem>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotBlank() }
            if (lines.size < 3) continue
            val questionParts = mutableListOf<String>()
            val options = mutableListOf<Pair<Char, String>>()
            var answerRaw: String? = null
            var explanation = ""
            for (line in lines) {
                val optMatch = OPTION_LINE_REGEX.matchEntire(line)
                val ansMatch = ANSWER_LINE_REGEX.matchEntire(line)
                val expMatch = EXPLANATION_LINE_REGEX.matchEntire(line)
                when {
                    optMatch != null && answerRaw == null -> {
                        val letter = optMatch.groupValues[1][0].uppercaseChar()
                        val text = optMatch.groupValues[2].trim()
                        if (text.isNotBlank()) options.add(letter to text)
                    }
                    ansMatch != null -> {
                        answerRaw = ansMatch.groupValues[1].trim()
                    }
                    expMatch != null -> {
                        explanation = expMatch.groupValues[1].trim()
                    }
                    options.isEmpty() -> {
                        questionParts.add(line)
                    }
                }
            }
            if (questionParts.isEmpty() || options.size < 2) continue
            val optTexts = options.map { it.second }
            val correctIdx = if (answerRaw != null) {
                val firstLetter = answerRaw.trim().removePrefix("(").firstOrNull()?.uppercaseChar()
                val byLetter = options.indexOfFirst { it.first == firstLetter }
                if (byLetter >= 0) byLetter else resolveCorrectIndex(answerRaw, optTexts)
            } else {
                0
            }
            sanitizeForTelegramPoll(
                McqItem(
                    question = questionParts.joinToString(" "),
                    options = optTexts,
                    correctOptionIndex = correctIdx,
                    explanation = explanation
                )
            )?.let { items.add(it) }
        }
        return items
    }
}
