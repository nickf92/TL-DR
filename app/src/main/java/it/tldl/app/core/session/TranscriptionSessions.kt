package it.tldl.app.core.session

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.VisibleForTesting
import it.tldl.app.core.audio.AudioProcessor
import it.tldl.app.core.audio.SharedAudioImporter
import it.tldl.app.core.database.HistoryRepository
import it.tldl.app.core.stt.LocalTextCleaner
import it.tldl.app.core.stt.ModelManager
import it.tldl.app.core.stt.SherpaOnnxEngine
import it.tldl.app.core.stt.TranscriptionPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The [TranscriptionSession] of the app process, with the real pipeline and STT engine. */
object TranscriptionSessions {

    /** How long the model stays in memory after the last transcription, for the next audio. */
    private const val ENGINE_IDLE_RELEASE_MS = 2 * 60 * 1000L

    @Volatile
    private var instance: TranscriptionSession? = null

    fun get(context: Context): TranscriptionSession =
        instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

    /** Replaces the session of the process, e.g. with a fake transcriber in tests. */
    @VisibleForTesting
    fun set(session: TranscriptionSession?) {
        synchronized(this) { instance = session }
    }

    private fun create(app: Context): TranscriptionSession {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val audioProcessor = AudioProcessor()
        val engine = SherpaOnnxEngine(app.assets)
        val modelManager = ModelManager(app)
        val textCleaner = LocalTextCleaner()
        // Guards the engine: never released while a transcription uses it.
        val engineMutex = Mutex()

        // Copies left by a previous process that was killed; as old as the ones the session expires.
        scope.launch { SharedAudioImporter.deleteOrphans(app.cacheDir, maxAgeMs = TranscriptionSession.AUDIO_MAX_AGE_MS) }

        val session = TranscriptionSession(scope, transcriber = { audio, onState ->
            val history = try {
                HistoryRepository.getInstance(app)
            } catch (t: Throwable) {
                null
            }
            val pipeline = TranscriptionPipeline(
                audioProcessor = audioProcessor,
                sttEngine = engine,
                modelManager = modelManager,
                textCleaner = textCleaner,
                historyRepository = history,
                releaseEngineAfterUse = false,
                // The session owns the audio: the result screen plays it back.
                deleteInputAfterUse = false,
            )
            engineMutex.withLock { pipeline.execute(audio, onState) }
        })

        fun releaseEngineIfUnused() {
            if (engineMutex.tryLock()) {
                try { engine.release() } finally { engineMutex.unlock() }
            }
        }

        // The model stays in memory between close transcriptions, then frees its RAM.
        scope.launch {
            session.busy.collectLatest { busy ->
                if (!busy) {
                    delay(ENGINE_IDLE_RELEASE_MS)
                    releaseEngineIfUnused()
                }
            }
        }
        app.registerComponentCallbacks(object : ComponentCallbacks2 {
            // The system needs memory: free the cached model unless a transcription is using it.
            override fun onTrimMemory(level: Int) = releaseEngineIfUnused()
            override fun onConfigurationChanged(newConfig: Configuration) {}
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = releaseEngineIfUnused()
        })
        return session
    }
}
