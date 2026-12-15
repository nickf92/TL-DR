package it.tldl.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SheetTitleTest {

    @Test
    fun `the title names the app the audio came from`() {
        assertEquals("Vocale da WhatsApp", sheetTitle("WhatsApp"))
        assertEquals("Vocale da Telegram", sheetTitle("Telegram"))
    }

    @Test
    fun `an unknown source gives a plain title`() {
        assertEquals("Vocale", sheetTitle(null))
        assertEquals("Vocale", sheetTitle(" "))
    }
}
