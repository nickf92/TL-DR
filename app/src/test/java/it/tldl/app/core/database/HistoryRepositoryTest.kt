package it.tldl.app.core.database

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HistoryRepositoryTest {

    @Test
    fun `new repository keeps persistent history disabled by default`() {
        val repo = HistoryRepository(dao = null)

        assertFalse(repo.isOptInEnabled)
    }

    @Test
    fun `fresh install keeps persistent history disabled`() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("tldl_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val repo = HistoryRepository(context = context, dao = null)

        assertFalse(repo.isOptInEnabled)
    }

    @Test
    fun testHistoryRepositorySavesInSessionMemoryByDefault() = runTest {
        val repo = HistoryRepository(dao = null, isOptInEnabled = false)
        repo.saveTranscription("audio_1.m4a", "Testo trascritto di prova")

        val recent = repo.getRecentTranscriptions()
        assertEquals(1, recent.size)
        assertEquals("audio_1.m4a", recent[0].fileName)
        assertEquals("Testo trascritto di prova", recent[0].transcribedText)
    }

    @Test
    fun testHistoryRepositoryClearsSessionMemory() = runTest {
        val repo = HistoryRepository(dao = null, isOptInEnabled = false)
        repo.saveTranscription("audio_2.mp3", "Trascrizione 2")
        repo.clearSessionMemory()

        val recent = repo.getRecentTranscriptions()
        assertTrue(recent.isEmpty())
    }

    @Test
    fun `session transcriptions have distinct identities and delete independently`() = runTest {
        val repo = HistoryRepository(dao = null, isOptInEnabled = false)
        repo.saveTranscription("first.m4a", "Prima")
        repo.saveTranscription("second.m4a", "Seconda")

        val saved = repo.getRecentTranscriptions()
        assertNotEquals(saved[0].id, saved[1].id)

        repo.deleteTranscription(saved[1].id)

        val remaining = repo.getRecentTranscriptions()
        assertEquals(listOf("second.m4a"), remaining.map { it.fileName })
    }
}
