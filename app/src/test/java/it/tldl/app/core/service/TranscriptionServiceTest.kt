package it.tldl.app.core.service

import android.content.Intent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TranscriptionServiceTest {

    @Test
    fun `service should start in Idle state`() = runTest {
        val controller = Robolectric.buildService(TranscriptionService::class.java)
        val service = controller.create().get()
        
        val currentState = TranscriptionService.state.value
        assertTrue(currentState is TranscriptionState.Idle)
    }

    @Test
    fun `service should transition to Decoding when ACTION_START is received`() = runTest {
        val controller = Robolectric.buildService(TranscriptionService::class.java)
        val service = controller.create().get()
        
        val intent = Intent(service, TranscriptionService::class.java).apply {
            action = TranscriptionService.ACTION_START
            putExtra(TranscriptionService.EXTRA_AUDIO_PATH, "/dummy/path.opus")
        }
        
        service.onStartCommand(intent, 0, 1)
        
        // This should trigger the state change. 
        // Note: Since it's in a coroutine, we might need to wait or use a more synchronous approach for the test.
        assertTrue(TranscriptionService.state.value is TranscriptionState.Decoding)
    }

    @Test
    fun `service should transition to Idle when ACTION_CANCEL is received`() = runTest {
        val controller = Robolectric.buildService(TranscriptionService::class.java)
        val service = controller.create().get()

        val cancelIntent = Intent(service, TranscriptionService::class.java).apply {
            action = TranscriptionService.ACTION_CANCEL
        }

        service.onStartCommand(cancelIntent, 0, 2)

        assertTrue(TranscriptionService.state.value is TranscriptionState.Idle)
    }

    @Test
    fun `ACTION_START without audio reports an error and stops the service`() = runTest {
        val controller = Robolectric.buildService(TranscriptionService::class.java)
        val service = controller.create().get()

        val intent = Intent(service, TranscriptionService::class.java).apply {
            action = TranscriptionService.ACTION_START
        }

        service.onStartCommand(intent, 0, 3)

        val state = TranscriptionService.state.value
        assertTrue(state is TranscriptionState.Error)
        assertEquals("Nessun file audio ricevuto", (state as TranscriptionState.Error).message)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `a new share never shows the result of the previous transcription`() = restoringIdle {
        TranscriptionService.reportImportFailure("vecchio errore")

        TranscriptionService.prepareForNewAudio()

        assertTrue(TranscriptionService.state.value is TranscriptionState.Decoding)
    }

    @Test
    fun `an unreadable shared audio ends in an error state`() = restoringIdle {
        TranscriptionService.prepareForNewAudio()

        TranscriptionService.reportImportFailure("Impossibile leggere il file audio")

        val state = TranscriptionService.state.value
        assertTrue(state is TranscriptionState.Error)
        assertEquals("Impossibile leggere il file audio", (state as TranscriptionState.Error).message)
    }

    /** The state is static: put it back to Idle so the order of the tests does not matter. */
    private fun restoringIdle(block: () -> Unit) {
        try {
            block()
        } finally {
            val service = Robolectric.buildService(TranscriptionService::class.java).create().get()
            service.onStartCommand(
                Intent(service, TranscriptionService::class.java).apply { action = TranscriptionService.ACTION_CANCEL },
                0,
                99
            )
        }
    }
}
