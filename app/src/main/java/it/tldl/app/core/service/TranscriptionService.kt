package it.tldl.app.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import it.tldl.app.core.audio.AudioProcessor
import it.tldl.app.core.stt.LocalTextCleaner
import it.tldl.app.core.stt.ModelManager
import it.tldl.app.core.stt.SherpaOnnxEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

import it.tldl.app.core.stt.TranscriptionPipeline

/**
 * The foreground service type of the transcription on [sdkInt]: media processing where it exists
 * (Android 15+), otherwise data sync, the only declared type that older versions accept.
 */
internal fun transcriptionServiceType(sdkInt: Int = Build.VERSION.SDK_INT): Int =
    if (sdkInt >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
    } else {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    }

class TranscriptionService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    private val audioProcessor = AudioProcessor()
    private lateinit var sttEngine: SherpaOnnxEngine
    private lateinit var modelManager: ModelManager
    private val textCleaner = LocalTextCleaner()
    private var currentTranscriptionJob: Job? = null
    /** The audio being transcribed, handed to the sheet reopened from the notification. */
    private var currentAudioPath: String? = null

    /** Guards the engine: one transcription at a time, never released while one runs. */
    private val engineMutex = Mutex()
    private var engineReleaseJob: Job? = null

    companion object {
        const val CHANNEL_ID = "tldl_transcription_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "ACTION_START"
        const val ACTION_CANCEL = "ACTION_CANCEL"
        const val EXTRA_AUDIO_PATH = "EXTRA_AUDIO_PATH"

        /** How long the model stays in memory after a transcription, for the next audio. */
        private const val ENGINE_IDLE_RELEASE_MS = 2 * 60 * 1000L

        private val _state = MutableStateFlow<TranscriptionState>(TranscriptionState.Idle)
        val state = _state.asStateFlow()

        /**
         * A new audio was shared: the sheet shows the preparation of this audio,
         * never the result of the previous one, while the audio is copied.
         */
        fun prepareForNewAudio() {
            _state.value = TranscriptionState.Decoding
        }

        /** The shared audio could not be read, so the service never started. */
        fun reportImportFailure(message: String) {
            _state.value = TranscriptionState.Error(message)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        modelManager = ModelManager(this)
        sttEngine = SherpaOnnxEngine(assets)
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        if (engineMutex.tryLock()) {
            try { sttEngine.release() } finally { engineMutex.unlock() }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // The system needs memory: free the cached model unless a transcription is using it.
        if (engineMutex.tryLock()) {
            try { sttEngine.release() } finally { engineMutex.unlock() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val audioPath = intent.getStringExtra(EXTRA_AUDIO_PATH)
                val notification = buildNotification(0, "Preparazione trascrizione...")
                enterForeground(notification)

                currentAudioPath = audioPath
                if (audioPath != null) {
                    startTranscription(File(audioPath))
                } else {
                    // startForeground was already called above, as startForegroundService requires.
                    _state.value = TranscriptionState.Error("Nessun file audio ricevuto")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                    } else {
                        @Suppress("DEPRECATION")
                        stopForeground(true)
                    }
                    stopSelf()
                }
            }
            ACTION_CANCEL -> {
                val notification = buildNotification(0, "Annullamento...", isFinished = true)
                enterForeground(notification)
                currentTranscriptionJob?.cancel()
                _state.value = TranscriptionState.Idle
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun enterForeground(notification: Notification) {
        // Not ServiceCompat: androidx.core 1.13 drops the types it does not know, such as
        // mediaProcessing, and Android 14+ refuses a foreground service with no type.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, transcriptionServiceType())
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    /** Android 15+ stops a media processing service after 6 hours: end the job cleanly first. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        currentTranscriptionJob?.cancel()
        _state.value = TranscriptionState.Error("Trascrizione interrotta: tempo massimo superato")
        updateNotification(0, "Trascrizione interrotta: tempo massimo superato", isFinished = true)
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private fun startTranscription(audioFile: File) {
        _state.value = TranscriptionState.Decoding
        engineReleaseJob?.cancel()
        currentTranscriptionJob = serviceScope.launch {
            try {
                val historyRepo = try {
                    it.tldl.app.core.database.HistoryRepository.getInstance(applicationContext)
                } catch (t: Throwable) { null }

                val pipeline = TranscriptionPipeline(
                    audioProcessor = audioProcessor,
                    sttEngine = sttEngine,
                    modelManager = modelManager,
                    textCleaner = textCleaner,
                    historyRepository = historyRepo,
                    releaseEngineAfterUse = false,
                    // The share sheet owns the audio: it plays it back and deletes it when closed.
                    deleteInputAfterUse = false
                )

                engineMutex.withLock {
                    pipeline.execute(audioFile) { state ->
                        _state.value = state
                        when (state) {
                            is TranscriptionState.Decoding -> updateNotification(0, "Decodifica audio...")
                            is TranscriptionState.Transcribing -> updateNotification(state.progress, if (state.progress <= 5) state.partialText else "Trascrizione: ${state.progress}%")
                            is TranscriptionState.Success -> updateNotification(100, "Trascrizione completata! Tocca per aprire.", isFinished = true)
                            is TranscriptionState.Error -> updateNotification(0, "Errore: ${state.message}", isFinished = true)
                            else -> {}
                        }
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    _state.value = TranscriptionState.Error(e.message ?: "Errore sconosciuto")
                    updateNotification(0, "Errore: ${e.message}", isFinished = true)
                }
            } finally {
                scheduleEngineRelease()
            }
        }
    }

    private fun scheduleEngineRelease() {
        engineReleaseJob?.cancel()
        engineReleaseJob = serviceScope.launch {
            delay(ENGINE_IDLE_RELEASE_MS)
            engineMutex.withLock { sttEngine.release() }
        }
    }

    private fun updateNotification(progress: Int, text: String, isFinished: Boolean = false) {
        try {
            val notification = buildNotification(progress, text, isFinished)
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, notification)
        } catch (t: Throwable) {
            // Ignore notification error if service unattached in tests
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Trascrizione Audio TL;DL",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Mostra l'avanzamento della trascrizione vocale in background"
                }
                val manager = getSystemService(NotificationManager::class.java)
                manager?.createNotificationChannel(channel)
            } catch (t: Throwable) {
                // Ignore channel creation error if unattached in tests
            }
        }
    }

    private fun buildNotification(progress: Int, statusText: String, isFinished: Boolean = false): Notification {
        val openIntent = Intent(this, it.tldl.app.TransparentShareActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            currentAudioPath?.let { putExtra(EXTRA_AUDIO_PATH, it) }
        }
        val pendingIntent = android.app.PendingIntent.getActivity(
            this,
            0,
            openIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("TL;DL Trascrizione Vocale")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setOngoing(!isFinished)
            .setAutoCancel(isFinished)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (!isFinished) {
            val cancelIntent = Intent(this, TranscriptionService::class.java).apply {
                action = ACTION_CANCEL
            }
            val cancelPendingIntent = android.app.PendingIntent.getService(
                this,
                1,
                cancelIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            val isIndeterminate = progress <= 0
            builder.setProgress(100, progress, isIndeterminate)
            builder.setSubText(if (!isIndeterminate) "$progress%" else "In lavorazione")
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Annulla",
                cancelPendingIntent
            )
        } else {
            builder.setProgress(0, 0, false)
            builder.setSubText("Completato")
            builder.addAction(
                android.R.drawable.ic_menu_view,
                "Apri",
                pendingIntent
            )
        }

        return builder.build()
    }

}
