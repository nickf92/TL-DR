package it.tldl.app.core.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationContentTest {

    @Test
    fun `a result shows the source app as title and the transcription as text`() {
        val content = resultContent(TranscriptionState.Success("Ci vediamo alle otto"), "WhatsApp")!!

        assertEquals("Vocale da WhatsApp", content.title)
        assertEquals("Ci vediamo alle otto", content.text)
        assertTrue(content.expandable)
    }

    @Test
    fun `without a known source the title says the transcription is done`() {
        val content = resultContent(TranscriptionState.Success("ciao"), null)!!

        assertEquals(TITLE_DONE, content.title)
    }

    @Test
    fun `an empty transcription says no speech was found`() {
        assertEquals("Nessun parlato riconosciuto", resultContent(TranscriptionState.Success(" "), null)!!.text)
    }

    @Test
    fun `an error shows its message`() {
        val content = resultContent(TranscriptionState.Error("Nessun modello scaricato"), "Telegram")!!

        assertEquals(TITLE_FAILED, content.title)
        assertEquals("Nessun modello scaricato", content.text)
        assertFalse(content.expandable)
    }

    @Test
    fun `a cancelled request has no result notification`() {
        assertNull(resultContent(TranscriptionState.Cancelled, "WhatsApp"))
        assertNull(resultContent(null, null))
    }

    @Test
    fun `progress keeps a generic title`() {
        assertEquals(TITLE_IN_PROGRESS, progressContent(TranscriptionState.Decoding)!!.title)
        assertEquals("40%", progressContent(TranscriptionState.Transcribing(40, "testo"))!!.text)
        assertNull(progressContent(TranscriptionState.Success("x")))
    }

    @Test
    fun `known messaging apps are named without asking the system`() {
        assertEquals("WhatsApp", sourceAppLabel("com.whatsapp") { "altro" })
        assertEquals("Telegram", sourceAppLabel("org.telegram.messenger"))
    }

    @Test
    fun `other apps are named by the system when it can`() {
        assertEquals("Registratore", sourceAppLabel("com.example.recorder") { "Registratore" })
        assertNull(sourceAppLabel("com.example.hidden") { null })
    }

    @Test
    fun `the share sheet and this app are not a source`() {
        assertNull(sourceAppLabel("com.android.intentresolver") { "Condividi" })
        assertNull(sourceAppLabel("it.tldl.app.debug") { "TL;DL" })
        assertNull(sourceAppLabel(null))
    }
}
