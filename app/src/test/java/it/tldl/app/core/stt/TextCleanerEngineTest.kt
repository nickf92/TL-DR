package it.tldl.app.core.stt

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCleanerEngineTest {

    private val cleaner = RuleBasedTextCleaner()

    @Test
    fun testRemovesCommonItalianFillers() {
        val input = "ciao ehm come stai mmm tutto bene"
        val expected = "Ciao come stai tutto bene"
        val actual = cleaner.cleanText(input)
        assertEquals(expected, actual)
    }

    @Test
    fun testRemovesMultipleSpokenIntercalari() {
        val input = "ehm allora uhm volevo mmm dire che eh va bene"
        val expected = "Allora volevo dire che va bene"
        val actual = cleaner.cleanText(input)
        assertEquals(expected, actual)
    }

    @Test
    fun testFixesPunctuationSpacingAndCapitalization() {
        val input = "ciao , come stai ? tutto bene . a domani !"
        val expected = "Ciao, come stai? Tutto bene. A domani!"
        val actual = cleaner.cleanText(input)
        assertEquals(expected, actual)
    }

    @Test
    fun testPreservesMeaningfulWords() {
        val input = "senta, che tipo di contratto? guardi, diciamo che insomma praticamente va bene, cioè benissimo."
        val expected = "Senta, che tipo di contratto? Guardi, diciamo che insomma praticamente va bene, cioè benissimo."
        assertEquals(expected, cleaner.cleanText(input))
    }

    @Test
    fun testKeepsEllipsisUrlsEmailsAndDecimalsIntact() {
        val input = "scrivimi a mario.rossi@example.com o vai su www.example.com, costa 3,5 euro..."
        val expected = "Scrivimi a mario.rossi@example.com o vai su www.example.com, costa 3,5 euro..."
        assertEquals(expected, cleaner.cleanText(input))
    }

    @Test
    fun testAddsMissingSpaceAfterPunctuation() {
        val input = "ciao,come stai?bene.Grazie"
        val expected = "Ciao, come stai? Bene. Grazie"
        assertEquals(expected, cleaner.cleanText(input))
    }

    @Test
    fun testHandlesBlankAndEmptyStrings() {
        assertEquals("", cleaner.cleanText(""))
        assertEquals("   ", cleaner.cleanText("   "))
    }

    @Test
    fun testLocalTextCleanerFallbackWithNullManager() {
        val localCleaner = LocalTextCleaner(null)
        val input = "ehm ciao mmm"
        val expected = "Ciao"
        val actual = localCleaner.cleanText(input)
        assertEquals(expected, actual)
    }
}
