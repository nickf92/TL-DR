package it.tldl.app.ui

import it.tldl.app.core.stt.ModelInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsPartsTest {

    @Test
    fun `memory reads in GB with a comma or in MB`() {
        assertEquals("3,1 GB", formatMemory(3200))
        assertEquals("1,0 GB", formatMemory(1024))
        assertEquals("850 MB", formatMemory(850))
    }

    @Test
    fun `model summary joins description and size`() {
        val model = ModelInfo("m", "Whisper Small", ramRequiredMb = 1200, sizeMb = 375, description = "Multilingua, più precisa")
        assertEquals("Multilingua, più precisa · 375 MB", modelSummary(model))
    }

    @Test
    fun `model summary without description shows only the size`() {
        assertEquals("150 MB", modelSummary(ModelInfo("m", "M", ramRequiredMb = 600, sizeMb = 150)))
    }

    @Test
    fun `model fit is said in words`() {
        assertEquals("Adatto al tuo telefono", modelFit(true))
        assertEquals("Potrebbe essere lento su questo telefono", modelFit(false))
    }
}
