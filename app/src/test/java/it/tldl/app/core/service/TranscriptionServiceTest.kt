package it.tldl.app.core.service

import android.content.Intent
import android.os.Looper
import it.tldl.app.core.session.TranscriptionSession
import it.tldl.app.core.session.TranscriptionSessions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TranscriptionServiceTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val gate = CompletableDeferred<Unit>()
    private lateinit var session: TranscriptionSession

    @Before
    fun setUp() {
        session = TranscriptionSession(scope, transcriber = { _, onState ->
            onState(TranscriptionState.Decoding)
            gate.await()
            onState(TranscriptionState.Success("fatto"))
        })
        TranscriptionSessions.set(session)
    }

    @After
    fun tearDown() {
        scope.cancel()
        TranscriptionSessions.set(null)
    }

    private fun startedService(): TranscriptionService {
        val service = Robolectric.buildService(TranscriptionService::class.java).create().get()
        service.onStartCommand(Intent(service, TranscriptionService::class.java).apply {
            action = TranscriptionService.ACTION_START
        }, 0, 1)
        shadowOf(Looper.getMainLooper()).idle()
        return service
    }

    private fun audio() = File.createTempFile("input_audio_", ".ogg").apply { writeText("audio") }

    @Test
    fun `without work the service stops at once`() {
        val service = startedService()

        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `the service stays in the foreground until the queue is empty`() {
        val id = session.submit { audio() }
        val service = startedService()

        assertFalse(shadowOf(service).isStoppedBySelf)
        assertEquals(TranscriptionState.Decoding, session.observe(id)!!.value)

        gate.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(TranscriptionState.Success("fatto"), session.observe(id)!!.value)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `the notification's cancel stops that request and then the service`() {
        val id = session.submit { audio() }
        val service = startedService()

        service.onStartCommand(Intent(service, TranscriptionService::class.java).apply {
            action = TranscriptionService.ACTION_CANCEL
            putExtra(TranscriptionService.EXTRA_REQUEST_ID, id)
        }, 0, 2)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(TranscriptionState.Cancelled, session.observe(id)!!.value)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }
}
