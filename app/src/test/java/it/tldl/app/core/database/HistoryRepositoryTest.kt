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
        val repo = HistoryRepository()

        assertFalse(repo.isOptInEnabled)
    }

    @Test
    fun `fresh install keeps persistent history disabled`() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("tldl_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val repo = HistoryRepository(context = context)

        assertFalse(repo.isOptInEnabled)
    }

    @Test
    fun testHistoryRepositorySavesInSessionMemoryByDefault() = runTest {
        val repo = HistoryRepository(isOptInEnabled = false)
        repo.saveTranscription("audio_1.m4a", "Testo trascritto di prova")

        val recent = repo.getRecentTranscriptions()
        assertEquals(1, recent.size)
        assertEquals("audio_1.m4a", recent[0].fileName)
        assertEquals("Testo trascritto di prova", recent[0].transcribedText)
    }

    @Test
    fun testHistoryRepositoryClearsSessionMemory() = runTest {
        val repo = HistoryRepository(isOptInEnabled = false)
        repo.saveTranscription("audio_2.mp3", "Trascrizione 2")
        repo.clearSessionMemory()

        val recent = repo.getRecentTranscriptions()
        assertTrue(recent.isEmpty())
    }

    @Test
    fun `session transcriptions have distinct identities and delete independently`() = runTest {
        val repo = HistoryRepository(isOptInEnabled = false)
        repo.saveTranscription("first.m4a", "Prima")
        repo.saveTranscription("second.m4a", "Seconda")

        val saved = repo.getRecentTranscriptions()
        assertNotEquals(saved[0].id, saved[1].id)

        repo.deleteTranscription(saved[1].id)

        val remaining = repo.getRecentTranscriptions()
        assertEquals(listOf("second.m4a"), remaining.map { it.fileName })
    }

    @Test
    fun `database is never opened while persistent history is disabled`() = runTest {
        var opened = 0
        val repo = HistoryRepository(daoProvider = { opened++; DaoState.KeyLost }, isOptInEnabled = false)

        repo.saveTranscription("audio.m4a", "Testo")
        repo.getRecentTranscriptions()
        repo.getHistoryFlow()
        repo.deleteTranscription(-1L)
        repo.clearAllTranscriptions()

        assertEquals(0, opened)
    }

    @Test
    fun `database is opened once when persistent history is enabled`() = runTest {
        var opened = 0
        val dao = io.mockk.mockk<TranscriptionDao>(relaxed = true)
        val repo = HistoryRepository(daoProvider = { opened++; DaoState.Open(dao) }, isOptInEnabled = true)

        repo.saveTranscription("audio.m4a", "Testo")
        repo.getRecentTranscriptions()

        assertEquals(1, opened)
        assertEquals(HistoryAvailability.AVAILABLE, repo.availability.value)
    }

    @Test
    fun `an unavailable database is tried again on the next access`() = runTest {
        var opened = 0
        val dao = io.mockk.mockk<TranscriptionDao>(relaxed = true)
        val repo = HistoryRepository(
            daoProvider = {
                opened++
                if (opened == 1) DaoState.Unavailable(IllegalStateException("KeyStore occupato")) else DaoState.Open(dao)
            },
            isOptInEnabled = true
        )

        repo.getRecentTranscriptions()
        assertEquals(HistoryAvailability.UNAVAILABLE, repo.availability.value)

        repo.saveTranscription("audio.m4a", "Testo")

        assertEquals(2, opened)
        assertEquals(HistoryAvailability.AVAILABLE, repo.availability.value)
        io.mockk.coVerify(exactly = 1) { dao.insert(any()) }
    }

    @Test
    fun `a lost key is reported apart from an empty history`() = runTest {
        val repo = HistoryRepository(daoProvider = { DaoState.KeyLost }, isOptInEnabled = true)

        val items = repo.getRecentTranscriptions()

        assertTrue(items.isEmpty())
        assertEquals(HistoryAvailability.KEY_LOST, repo.availability.value)
    }

    @Test
    fun `reset deletes the store and the next access opens a new one`() = runTest {
        var reset = 0
        var lost = true
        val dao = io.mockk.mockk<TranscriptionDao>(relaxed = true)
        val repo = HistoryRepository(
            daoProvider = { if (lost) DaoState.KeyLost else DaoState.Open(dao) },
            isOptInEnabled = true,
            resetStore = { reset++; lost = false }
        )
        repo.getRecentTranscriptions()

        repo.resetPersistentHistory()
        repo.saveTranscription("audio.m4a", "Testo")

        assertEquals(1, reset)
        assertEquals(HistoryAvailability.AVAILABLE, repo.availability.value)
        io.mockk.coVerify(exactly = 1) { dao.insert(any()) }
    }

    @Test
    fun `turning history off can delete the saved transcriptions and their key`() = runTest {
        var reset = 0
        val repo = HistoryRepository(
            daoProvider = { DaoState.Open(io.mockk.mockk(relaxed = true)) },
            isOptInEnabled = true,
            resetStore = { reset++ },
            savedStoreExists = { reset == 0 }
        )
        assertTrue(repo.hasSavedHistory())

        repo.disablePersistentHistory(deleteSaved = true)

        assertFalse(repo.isOptInEnabled)
        assertEquals(1, reset)
        assertFalse(repo.hasSavedHistory())
    }

    @Test
    fun `turning history off can keep the saved transcriptions hidden`() = runTest {
        var reset = 0
        val dao = io.mockk.mockk<TranscriptionDao>(relaxed = true)
        val repo = HistoryRepository(
            daoProvider = { DaoState.Open(dao) },
            isOptInEnabled = true,
            resetStore = { reset++ },
            savedStoreExists = { true }
        )

        repo.disablePersistentHistory(deleteSaved = false)
        repo.getRecentTranscriptions()

        assertFalse(repo.isOptInEnabled)
        assertEquals(0, reset)
        assertTrue(repo.hasSavedHistory())
        io.mockk.coVerify(exactly = 0) { dao.getAll() }
    }
}
