package com.example.model

/**
 * 100% offline, zero-API, <5ms MCQ parser supporting Hindi, Hinglish, and English pasted text.
 * Supports:
 * - Question headers: "1.", "1)", "Q1.", "Q.1", "Q 1:", "प्रश्न 1:", "प्र. 1"
 * - Options (multi-line or same-line): "(A)", "A.", "A)", "a.", "(क)", "(ख)", "(ग)", "(घ)", "1)", "2)", "3)", "4)"
 * - Correct answers: "Answer: B", "Ans: C", "उत्तर: B", "सही उत्तर: (A)", or inline "*", "✓", "✔", "✅"
 * - Optional explanations: "Explanation: ...", "Exp: ...", "व्याख्या: ...", "स्पष्टीकरण: ..."
 */
data class OfflineParseResult(
    val draft: QuizDraft,
    val warningMessages: List<String> = emptyList(),
    val elapsedMs: Long = 0L
)

object OfflineMcqParser {

    val SAMPLE_TEXT: String = """
        1. Which organelle is known as the powerhouse of the cell?
        (A) Ribosome
        (B) Mitochondria *
        (C) Golgi body
        (D) Lysosome
        Explanation: Mitochondria generate ATP through cellular respiration.

        प्रश्न 2: जल का रासायनिक सूत्र क्या है?
        (क) CO2
        (ख) H2O
        (ग) NaCl
        (घ) O2
        सही उत्तर: (ख)
        व्याख्या: जल में दो हाइड्रोजन और एक ऑक्सीजन परमाणु होते हैं।

        Q3. What is the SI unit of electric current?
        A) Volt
        B) Ohm
        C) Ampere ✓
        D) Watt
        Ans: C
        Explanation: Electric current is measured in Amperes (A).

        4. भारत की राजधानी क्या है?
        A. मुंबई   B. नई दिल्ली   C. कोलकाता   D. चेन्नई
        उत्तर: B
    """.trimIndent()

    private val QUESTION_PREFIX_REGEX = Regex(
        """^\s*(?:(?:Q\.?|प्रश्न|प्र\.?)\s*\d+(?:[\.\):\-]\s*|\s+)|\d+[\.\):\-]\s*)(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val ANSWER_LINE_REGEX = Regex(
        """^\s*(?:correct\s*answer|right\s*answer|correct|answer|ans\.?|सही\s*उत्तर|उत्तर)\s*[:=\-\s]\s*\(?([A-Da-dकखगघ1-4])\)?.*$""",
        RegexOption.IGNORE_CASE
    )

    private val EXPLANATION_LINE_REGEX = Regex(
        """^\s*(?:explanation|exp\.?|solution|note|व्याख्या|स्पष्टीकरण|हल)\s*[:=\-]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val OPTION_START_REGEX = Regex(
        """^\s*(?:\(([A-Da-dकखगघ1-4])\)|([A-Da-dकखगघ1-4])[\.\)])\s*(.+)$"""
    )

    // Detects multiple options on a single line, e.g. "(A) Foo (B) Bar (C) Baz (D) Qux" or "A. Foo B. Bar C. Baz D. Qux"
    private val INLINE_OPTION_MARKER_REGEX = Regex(
        """(?:^|\s+)(?:\(([A-Da-dकखगघ1-4])\)|([A-Da-dकखगघ1-4])[\.\)])\s+"""
    )

    private val INLINE_CORRECT_MARKERS = listOf("✅", "✔", "✓", "*")

    private class MutableBlock(
        var question: String = "",
        val options: MutableList<String> = mutableListOf(),
        var correctIndex: Int? = null,
        var explanation: String = ""
    ) {
        fun isMeaningful(): Boolean = question.isNotBlank() && options.size >= 2
    }

    fun parse(
        rawText: String,
        fallbackTitle: String = "Pasted MCQ Quiz"
    ): Result<OfflineParseResult> {
        val startedNs = System.nanoTime()
        val normalized = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()

        if (normalized.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Paste your MCQ questions first (or tap 'Load Sample Format').")
            )
        }

        val lines = normalized.lines()
        val blocks = mutableListOf<MutableBlock>()
        var current: MutableBlock? = null
        var inExplanation = false

        fun flushCurrent() {
            val block = current
            if (block != null && block.isMeaningful()) {
                blocks.add(block)
            }
            current = null
            inExplanation = false
        }

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isBlank()) {
                inExplanation = false
                continue
            }

            // 1. Explanation line
            val expMatch = EXPLANATION_LINE_REGEX.matchEntire(line)
            if (expMatch != null && current != null) {
                current!!.explanation = expMatch.groupValues[1].trim()
                inExplanation = true
                continue
            }

            // 2. Explicit Answer line
            val ansMatch = ANSWER_LINE_REGEX.matchEntire(line)
            if (ansMatch != null && current != null) {
                val label = ansMatch.groupValues[1]
                val idx = optionLabelToIndex(label)
                if (idx != null) {
                    current!!.correctIndex = idx
                }
                inExplanation = false
                continue
            }

            // 3. Inline multi-option line (e.g. "A. One  B. Two  C. Three  D. Four")
            val inlineMatches = INLINE_OPTION_MARKER_REGEX.findAll(line).toList()
            if (inlineMatches.size >= 2 && current != null) {
                val extracted = extractInlineOptions(line, inlineMatches)
                for ((optIdx, rawOptText) in extracted) {
                    val (cleanOpt, markedCorrect) = stripCorrectMarkers(rawOptText)
                    if (cleanOpt.isNotBlank()) {
                        placeOption(current!!, optIdx, cleanOpt)
                        if (markedCorrect) current!!.correctIndex = optIdx
                    }
                }
                inExplanation = false
                continue
            }

            // 4. Single option line (e.g. "(A) Mitochondria *", "B) H2O", "(ख) जल")
            val optMatch = OPTION_START_REGEX.matchEntire(line)
            if (optMatch != null && current != null) {
                // Edge case: "1. Question text" matches OPTION_START_REGEX if it starts with "1."
                // If current block has NO options yet and marker is a digit ("1)" / "1."), treat as a new question
                val label = optMatch.groupValues[1].ifBlank { optMatch.groupValues[2] }
                val body = optMatch.groupValues[3].trim()
                val isNumericPrefix = label.length == 1 && label[0] in '1'..'4'
                val isLikelyNextQuestion = isNumericPrefix &&
                    (current!!.options.size >= 2 || current!!.correctIndex != null)

                val startsWithDot = line.startsWith("$label.")
                if (isLikelyNextQuestion && startsWithDot) {
                    flushCurrent()
                    val qMatch = QUESTION_PREFIX_REGEX.matchEntire(line)
                    current = MutableBlock(question = qMatch?.groupValues?.get(1)?.trim() ?: body)
                    inExplanation = false
                    continue
                }

                val optIdx = optionLabelToIndex(label)
                if (optIdx != null && (current!!.question.isNotBlank() || current!!.options.isNotEmpty())) {
                    val (cleanOpt, markedCorrect) = stripCorrectMarkers(body)
                    if (cleanOpt.isNotBlank()) {
                        placeOption(current!!, optIdx, cleanOpt)
                        if (markedCorrect) current!!.correctIndex = optIdx
                    }
                    inExplanation = false
                    continue
                }
            }

            // 5. Question header line ("1.", "Q1.", "प्रश्न 1:", etc.)
            val qMatch = QUESTION_PREFIX_REGEX.matchEntire(line)
            if (qMatch != null) {
                if (current != null && (current!!.options.isNotEmpty() || current!!.question.isNotBlank())) {
                    flushCurrent()
                }
                val qText = qMatch.groupValues[1].trim()
                // Also handle question + inline options on same line
                current = MutableBlock(question = qText)
                inExplanation = false
                continue
            }

            // 6. Plain continuation line or plain un-numbered question
            val active = current
            when {
                active == null -> {
                    current = MutableBlock(question = line)
                }
                inExplanation -> {
                    active.explanation = (active.explanation + " " + line).trim()
                }
                active.options.isEmpty() -> {
                    active.question = (active.question + " " + line).trim()
                }
                else -> {
                    // Previous block already has options -> this plain line starts the next question
                    flushCurrent()
                    current = MutableBlock(question = line)
                }
            }
        }
        flushCurrent()

        if (blocks.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(
                    "Could not detect any complete MCQs. Include question text + at least 2 options (A/B/C/D or क/ख/ग/घ), or tap 'Load Sample Format'."
                )
            )
        }

        val warnings = mutableListOf<String>()
        val items = blocks.mapIndexed { idx, block ->
            val cleanQuestion = block.question.trim()
            val trimmedOptions = block.options
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(4)
                .toMutableList()

            if (trimmedOptions.size < 2) {
                trimmedOptions.add("Option B")
            }

            val safeCorrectIndex = (block.correctIndex ?: 0).coerceIn(0, trimmedOptions.lastIndex)
            val stripped = com.example.data.McqJsonParser.stripLeadingNumber(cleanQuestion).ifBlank { cleanQuestion }
            val numberedQuestion = "${idx + 1}. $stripped"

            if (numberedQuestion.length > 300) {
                warnings.add("Q${idx + 1} is ${numberedQuestion.length}/300 chars (trim before sending as poll).")
            }
            trimmedOptions.forEachIndexed { oIdx, opt ->
                if (opt.length > 100) {
                    warnings.add("Q${idx + 1} option ${'A' + oIdx} is ${opt.length}/100 chars.")
                }
            }
            val cleanExp = block.explanation.trim()
            if (cleanExp.length > 200) {
                warnings.add("Q${idx + 1} explanation is ${cleanExp.length}/200 chars.")
            }

            McqItem(
                question = numberedQuestion,
                options = trimmedOptions,
                correctOptionIndex = safeCorrectIndex,
                explanation = cleanExp
            )
        }

        val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
        return Result.success(
            OfflineParseResult(
                draft = QuizDraft(
                    topicTitle = fallbackTitle.trim().ifBlank { "Offline MCQ Quiz" },
                    items = items,
                    extractedConcepts = "Parsed locally offline (Zero API) in ${elapsedMs} ms."
                ),
                warningMessages = warnings,
                elapsedMs = elapsedMs
            )
        )
    }

    private fun extractInlineOptions(
        line: String,
        matches: List<MatchResult>
    ): List<Pair<Int, String>> {
        val result = mutableListOf<Pair<Int, String>>()
        for (i in matches.indices) {
            val match = matches[i]
            val label = match.groupValues[1].ifBlank { match.groupValues[2] }
            val optIdx = optionLabelToIndex(label) ?: continue
            val valueStart = match.range.last + 1
            val valueEnd = if (i + 1 < matches.size) matches[i + 1].range.first else line.length
            if (valueStart <= valueEnd) {
                result.add(optIdx to line.substring(valueStart, valueEnd).trim())
            }
        }
        return result
    }

    private fun placeOption(block: MutableBlock, targetIdx: Int, text: String) {
        if (targetIdx !in 0..3) return
        if (targetIdx == block.options.size) {
            block.options.add(text)
        } else if (targetIdx < block.options.size) {
            block.options[targetIdx] = text
        } else {
            while (block.options.size < targetIdx) {
                block.options.add("")
            }
            block.options.add(text)
        }
    }

    private fun stripCorrectMarkers(rawText: String): Pair<String, Boolean> {
        var text = rawText.trim()
        var isCorrect = false
        for (marker in INLINE_CORRECT_MARKERS) {
            if (text.contains(marker)) {
                isCorrect = true
                text = text.replace(marker, "")
            }
        }
        // Clean trailing punctuation left behind like "(✓)" or "()"
        text = text.replace(Regex("""\(\s*\)$"""), "").trim()
        return text to isCorrect
    }

    private fun optionLabelToIndex(rawLabel: String): Int? = when (rawLabel.trim().lowercase()) {
        "a", "क", "1" -> 0
        "b", "ख", "2" -> 1
        "c", "ग", "3" -> 2
        "d", "घ", "4" -> 3
        else -> null
    }
}
