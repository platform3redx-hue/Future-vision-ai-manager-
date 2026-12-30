package com.example

import com.example.model.OfflineMcqParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMcqParserTest {

    @Test
    fun sampleText_parsesAllFourMixedQuestionsFast() {
        val result = OfflineMcqParser.parse(OfflineMcqParser.SAMPLE_TEXT).getOrThrow()

        assertTrue("Expected offline parse < 50ms, was ${result.elapsedMs}ms", result.elapsedMs < 50L)
        assertTrue(result.warningMessages.isEmpty())
        assertEquals(4, result.draft.items.size)

        val q1 = result.draft.items[0]
        assertEquals("1. Which organelle is known as the powerhouse of the cell?", q1.question)
        assertEquals(listOf("Ribosome", "Mitochondria", "Golgi body", "Lysosome"), q1.options)
        assertEquals(1, q1.correctOptionIndex)
        assertEquals("Mitochondria generate ATP through cellular respiration.", q1.explanation)

        val q2 = result.draft.items[1]
        assertEquals("2. जल का रासायनिक सूत्र क्या है?", q2.question)
        assertEquals(listOf("CO2", "H2O", "NaCl", "O2"), q2.options)
        assertEquals(1, q2.correctOptionIndex)
        assertEquals("जल में दो हाइड्रोजन और एक ऑक्सीजन परमाणु होते हैं।", q2.explanation)

        val q3 = result.draft.items[2]
        assertEquals("3. What is the SI unit of electric current?", q3.question)
        assertEquals(listOf("Volt", "Ohm", "Ampere", "Watt"), q3.options)
        assertEquals(2, q3.correctOptionIndex)
        assertEquals("Electric current is measured in Amperes (A).", q3.explanation)

        val q4 = result.draft.items[3]
        assertEquals("4. भारत की राजधानी क्या है?", q4.question)
        assertEquals(listOf("मुंबई", "नई दिल्ली", "कोलकाता", "चेन्नई"), q4.options)
        assertEquals(1, q4.correctOptionIndex)
    }

    @Test
    fun hindiAndNumericOptionsWithParenthesesInNextQuestion_parseCleanly() {
        val raw = """
            1. Which planet is closest to the Sun?
            1) Venus
            2) Mercury *
            3) Mars
            4) Earth

            2. Which gas (in air) helps combustion?
            (A) Nitrogen
            (B) Oxygen ✅
            (C) Argon
            (D) Helium
            व्याख्या: ऑक्सीजन दहन में सहायक गैस है।
        """.trimIndent()

        val result = OfflineMcqParser.parse(raw).getOrThrow()
        assertEquals(2, result.draft.items.size)
        assertEquals(1, result.draft.items[0].correctOptionIndex)
        assertEquals("Mercury", result.draft.items[0].options[1])
        assertEquals("2. Which gas (in air) helps combustion?", result.draft.items[1].question)
        assertEquals(1, result.draft.items[1].correctOptionIndex)
        assertEquals("Oxygen", result.draft.items[1].options[1])
        assertEquals("ऑक्सीजन दहन में सहायक गैस है।", result.draft.items[1].explanation)
    }

    @Test
    fun hinglishAndLongAnswerText_extractCorrectIndex() {
        val raw = """
            Q.1 ADH ki kami se kya hota hai?
            (A) Jal ka punah avshoshan badh jata hai
            (B) Jal ka punah avshoshan ghat jata hai
            (C) Mutra banna band ho jata hai
            (D) Filtration ruk jata hai
            सही उत्तर: (B) Jal ka punah avshoshan ghat jata hai
        """.trimIndent()

        val result = OfflineMcqParser.parse(raw).getOrThrow()
        assertEquals(1, result.draft.items.size)
        assertEquals(1, result.draft.items[0].correctOptionIndex)
        assertEquals("1. ADH ki kami se kya hota hai?", result.draft.items[0].question)
    }

    @Test
    fun telegramLengthWarnings_areEmittedForOversizedItems() {
        val longQ = "Q".repeat(310)
        val longOpt = "O".repeat(105)
        val longExp = "E".repeat(210)
        val raw = """
            1. $longQ
            A. $longOpt
            B. Short option
            Answer: A
            Explanation: $longExp
        """.trimIndent()

        val result = OfflineMcqParser.parse(raw).getOrThrow()
        assertEquals(1, result.draft.items.size)
        assertTrue(result.warningMessages.any { it.contains("/300") })
        assertTrue(result.warningMessages.any { it.contains("/100") })
        assertTrue(result.warningMessages.any { it.contains("/200") })
    }

    @Test
    fun blankOrIncompleteInput_returnsFailure() {
        assertTrue(OfflineMcqParser.parse("   \n  ").isFailure)
        assertTrue(OfflineMcqParser.parse("Just a random sentence without options").isFailure)
    }
}
