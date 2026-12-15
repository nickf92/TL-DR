package it.tldl.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import it.tldl.app.core.audio.SharedAudioImporter
import it.tldl.app.core.service.TranscriptionService
import it.tldl.app.core.service.TranscriptionState
import it.tldl.app.core.session.TranscriptionSession
import it.tldl.app.core.session.TranscriptionSessions
import it.tldl.app.ui.TranscriptionBottomSheet
import it.tldl.app.ui.batchLabel
import it.tldl.app.ui.batchSummary
import it.tldl.app.ui.unfinished
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TransparentShareActivity : ComponentActivity() {

    companion object {
        private const val KEY_REQUEST_IDS = "request_ids"
        private const val KEY_SELECTED = "selected"
    }

    private lateinit var session: TranscriptionSession
    /** The transcriptions this sheet owns, one per shared voice note, in queue order. */
    private var requestIds: List<Long> = emptyList()
    /** Which of [requestIds] the sheet shows. */
    private val selected = mutableIntStateOf(0)
    /** The transcription shown: the only one whose audio the player reads. */
    private val requestId: Long? get() = requestIds.getOrNull(selected.intValue)
    private var activeMediaPlayer: android.media.MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val audioUris: List<Uri> = sharedAudioUris(intent)

        session = TranscriptionSessions.get(this)
        // After a rotation, or reopened from the notification: the same transcriptions.
        val restored = savedInstanceState?.getLongArray(KEY_REQUEST_IDS)?.toList()
            ?: listOfNotNull(intent?.getLongExtra(TranscriptionService.EXTRA_REQUEST_ID, -1L)?.takeIf { it >= 0 })
        // The process was restarted: the transcriptions it ran are gone.
        requestIds = restored.filter { session.observe(it) != null }
        val lost = restored.isNotEmpty() && requestIds.isEmpty()
        selected.intValue = savedInstanceState?.getInt(KEY_SELECTED) ?: 0

        if (savedInstanceState == null && requestIds.isEmpty() && audioUris.isNotEmpty()) {
            // Submitted in order: the session transcribes them one after the other.
            val source = sharingAppName()
            requestIds = audioUris.map { submit(it, source) }
            ShareShortcuts.reportUsed(this)
        }
        selected.intValue = selected.intValue.coerceIn(0, (requestIds.size - 1).coerceAtLeast(0))

        val noRequest: StateFlow<TranscriptionState> = MutableStateFlow(
            TranscriptionState.Error(
                if (lost) "Trascrizione non più disponibile" else "Nessun file audio ricevuto"
            )
        )

        setContent {
            it.tldl.app.ui.theme.TLDLTheme {
                val index = selected.intValue
                val shownId = requestIds.getOrNull(index)
                val state by remember(shownId) { shownId?.let { session.observe(it) } ?: noRequest }.collectAsState()
                // Every note of the batch, for the summary line.
                val batchStates = requestIds.map { id -> (session.observe(id) ?: noRequest).collectAsState().value }
                var isAudioPlaying by remember { mutableStateOf(false) }
                var playbackPositionMs by remember { mutableLongStateOf(0L) }
                var playbackDurationMs by remember { mutableLongStateOf(0L) }

                // Another note shown: its own audio, from the start.
                LaunchedEffect(shownId) {
                    releasePlayer()
                    isAudioPlaying = false
                    playbackPositionMs = 0L
                    playbackDurationMs = 0L
                }

                // Follows the player while it plays; once paused or finished, keeps the last position.
                LaunchedEffect(isAudioPlaying) {
                    do {
                        activeMediaPlayer?.let { player ->
                            val duration = player.duration.toLong()
                            val position = player.currentPosition.toLong()
                            playbackDurationMs = duration
                            // At the end the player rewinds: don't leave a full bar behind.
                            playbackPositionMs = if (!isAudioPlaying && position >= duration - 200) 0L else position
                        }
                        if (isAudioPlaying) delay(200)
                    } while (isAudioPlaying)
                }

                val progressPercent = when (state) {
                    is TranscriptionState.Transcribing -> (state as TranscriptionState.Transcribing).progress
                    is TranscriptionState.Decoding -> 0
                    is TranscriptionState.Success -> 100
                    else -> 0
                }

                val transcribedText = when (state) {
                    is TranscriptionState.Transcribing -> (state as TranscriptionState.Transcribing).partialText
                    is TranscriptionState.Success -> (state as TranscriptionState.Success).text
                    is TranscriptionState.Error -> "Errore: ${(state as TranscriptionState.Error).message}"
                    is TranscriptionState.Cancelled -> "Trascrizione annullata"
                    else -> ""
                }

                val isFinished = state.isTerminal
                // Read again at every state change: the audio is ready once copied.
                val isAudioAvailable = requestId?.let { id -> session.audioOf(id) } != null

                // Open the audio as soon as it is there: the slider shows its length before Play.
                LaunchedEffect(isAudioAvailable, shownId) {
                    if (isAudioAvailable) {
                        preparedPlayer { isAudioPlaying = false }?.let { player ->
                            playbackDurationMs = player.duration.toLong()
                        }
                    }
                }

                TranscriptionBottomSheet(
                    progressPercent = progressPercent,
                    transcribedText = transcribedText,
                    isFinished = isFinished,
                    isPlayingAudio = isAudioPlaying,
                    isAudioAvailable = isAudioAvailable,
                    playbackPositionMs = playbackPositionMs,
                    playbackDurationMs = playbackDurationMs,
                    onCopyClick = { textToCopy ->
                        copyToClipboard(textToCopy)
                    },
                    onShareClick = { textToShare ->
                        shareText(textToShare)
                    },
                    onPlayAudioClick = {
                        toggleAudioPlayback { playing ->
                            isAudioPlaying = playing
                        }
                    },
                    onSeekAudio = { positionMs ->
                        activeMediaPlayer?.let { player ->
                            try {
                                player.seekTo(positionMs.toInt())
                                playbackPositionMs = positionMs
                            } catch (e: IllegalStateException) {
                                android.util.Log.e("TransparentShareActivity", "Cannot seek the audio", e)
                            }
                        }
                    },
                    onDismiss = {
                        finish()
                    },
                    onGoToSettings = {
                        val intent = Intent(this@TransparentShareActivity, MainActivity::class.java)
                        startActivity(intent)
                        finish()
                    },
                    onOpenApp = {
                        val intent = Intent(this@TransparentShareActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(intent)
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            overrideActivityTransition(
                                OVERRIDE_TRANSITION_OPEN,
                                R.anim.slide_in_up,
                                R.anim.slide_out_top
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            overridePendingTransition(R.anim.slide_in_up, R.anim.slide_out_top)
                        }
                        finish()
                    },
                    onCancelClick = {
                        requestId?.let { session.cancel(it) }
                        // With other notes still running, stay to show them.
                        if (unfinished(requestIds) { session.observe(it)?.value ?: TranscriptionState.Cancelled }.isEmpty()) finish()
                    },
                    isQueued = state is TranscriptionState.Queued || state is TranscriptionState.Idle,
                    batchLabel = batchLabel(index, requestIds.size),
                    batchSummary = batchSummary(batchStates),
                    onPreviousClick = if (index > 0) ({ selected.intValue = index - 1 }) else null,
                    onNextClick = if (index < requestIds.size - 1) ({ selected.intValue = index + 1 }) else null,
                    onCancelAllClick = if (requestIds.size > 1) ({
                        unfinished(requestIds) { session.observe(it)?.value ?: TranscriptionState.Cancelled }.forEach { session.cancel(it) }
                        finish()
                    }) else null
                )
            }
        }
    }

    /**
     * The player for this request's audio, prepared but not started, so the
     * slider knows the length and can seek before the first Play. Null while
     * the audio is not there yet or cannot be opened.
     */
    private fun preparedPlayer(onCompleted: () -> Unit): android.media.MediaPlayer? {
        activeMediaPlayer?.let { return it }
        val file = requestId?.let { session.audioOf(it) } ?: return null
        return try {
            android.media.MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { finished ->
                    // Back to the start: Play restarts the audio.
                    finished.seekTo(0)
                    onCompleted()
                }
            }.also { activeMediaPlayer = it }
        } catch (e: Exception) {
            android.util.Log.e("TransparentShareActivity", "Cannot open the audio file", e)
            null
        }
    }

    private fun toggleAudioPlayback(onStateChanged: (Boolean) -> Unit) {
        val player = preparedPlayer { onStateChanged(false) }
        if (player == null) {
            Toast.makeText(this, "Impossibile riprodurre l'audio", Toast.LENGTH_SHORT).show()
            onStateChanged(false)
            return
        }

        try {
            if (player.isPlaying) {
                player.pause()
                onStateChanged(false)
            } else {
                if (player.currentPosition >= player.duration - 100) {
                    player.seekTo(0)
                }
                player.start()
                onStateChanged(true)
            }
        } catch (e: Exception) {
            android.util.Log.e("TransparentShareActivity", "Error playing audio file", e)
            Toast.makeText(this, "Impossibile riprodurre l'audio", Toast.LENGTH_SHORT).show()
            onStateChanged(false)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLongArray(KEY_REQUEST_IDS, requestIds.toLongArray())
        outState.putInt(KEY_SELECTED, selected.intValue)
    }

    override fun onDestroy() {
        super.onDestroy()
        releasePlayer()

        // Closed for good (not a rotation): the session may delete the audio.
        if (isFinishing) requestIds.forEach { session.release(it) }
    }

    private fun releasePlayer() {
        try {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        } catch (e: Exception) {}
        activeMediaPlayer = null
    }

    /** Every audio file of a share, one or several, in the order they were shared. */
    private fun sharedAudioUris(intent: Intent?): List<Uri> = when (intent?.action) {
        Intent.ACTION_SEND -> listOfNotNull(
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
        )
        Intent.ACTION_SEND_MULTIPLE -> (
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            }
        ).orEmpty().filterNotNull().distinct()
        else -> emptyList()
    }

    /** The app that shared the audio, when Android tells it, for the notification title. */
    private fun sharingAppName(): String? {
        val packageName = referrer?.takeIf { it.scheme == "android-app" }?.host
        return it.tldl.app.core.service.sourceAppLabel(packageName) { name ->
            try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString()
            } catch (e: Exception) {
                null // not visible to this app
            }
        }
    }

    /** Queues the shared audio in the session and keeps the process in the foreground for it. */
    private fun submit(uri: Uri, source: String?): Long {
        val appContext = applicationContext
        val resolver = contentResolver
        val id = session.submit(source = source) {
            val target = SharedAudioImporter.cacheFileFor(appContext.cacheDir, resolver.getType(uri))
            SharedAudioImporter.import(resolver, uri, target)
        }
        val intent = Intent(appContext, TranscriptionService::class.java).apply {
            action = TranscriptionService.ACTION_START
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        } catch (e: Exception) {
            // The transcription still runs, only without the foreground notification.
            android.util.Log.e("TransparentShareActivity", "Cannot start the foreground service", e)
        }
        return id
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Trascrizione Vocale", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(this, "Testo copiato negli appunti!", Toast.LENGTH_SHORT).show()
    }

    private fun shareText(text: String) {
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        startActivity(Intent.createChooser(sendIntent, "Condividi testo trascritto"))
    }
}
