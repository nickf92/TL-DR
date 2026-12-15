package it.tldl.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardTest {

    @Test
    fun `Android 13 and later confirm the copy themselves`() {
        assertTrue(systemConfirmsCopy(33))
        assertTrue(systemConfirmsCopy(37))
    }

    @Test
    fun `older Android needs the app to confirm the copy`() {
        assertFalse(systemConfirmsCopy(32))
        assertFalse(systemConfirmsCopy(26))
    }
}
