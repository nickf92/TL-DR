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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import it.tldl.app.core.audio.SharedAudioImporter
import it.tldl.app.core.service.TranscriptionService
import it.tldl.app.core.service.TranscriptionState
import it.tldl.app.ui.TranscriptionBottomSheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class TransparentShareActivity : ComponentActivity() {

    companion object {
        /** Copies of shared audio; not tied to the activity, which a rotation recreates. */
        private val importScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private const val KEY_AUDIO_PATH = "audio_path"
    }

    private var activeMediaPlayer: android.media.MediaPlayer? = null
    /** The copied audio this sheet plays back and deletes when it closes for good. */
    private var audioFile by mutableStateOf<File?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val audioUri: Uri? = if (intent?.action == Intent.ACTION_SEND) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
        } else if (intent?.action == Intent.ACTION_SEND_MULTIPLE) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)?.firstOrNull()
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.firstOrNull()
            }
        } else null

        // After a rotation, or reopened from the notification: the audio of the same transcription.
        audioFile = SharedAudioImporter.ownedAudio(
            cacheDir,
            savedInstanceState?.getString(KEY_AUDIO_PATH)
                ?: intent?.getStringExtra(TranscriptionService.EXTRA_AUDIO_PATH)
        )?.takeIf { it.exists() }

        // Prevent restarting transcription service on orientation change or config change
        if (savedInstanceState == null && audioUri != null) {
            TranscriptionService.prepareForNewAudio()
            startTranscriptionService(audioUri)
        }

        setContent {
            it.tldl.app.ui.theme.TLDLTheme {
                val state by TranscriptionService.state.collectAsState()
                var isAudioPlaying by remember { mutableStateOf(false) }
                var playbackPositionMs by remember { mutableLongStateOf(0L) }
                var playbackDurationMs by remember { mutableLongStateOf(0L) }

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
                    else -> ""
                }

                val isFinished = state is TranscriptionState.Success || state is TranscriptionState.Error

                TranscriptionBottomSheet(
                    progressPercent = progressPercent,
                    transcribedText = transcribedText,
                    isFinished = isFinished,
                    isPlayingAudio = isAudioPlaying,
                    isAudioAvailable = audioFile != null,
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
                        val cancelIntent = Intent(this@TransparentShareActivity, TranscriptionService::class.java).apply {
                            action = TranscriptionService.ACTION_CANCEL
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            startForegroundService(cancelIntent)
                        } else {
                            startService(cancelIntent)
                        }
                        finish()
                    }
                )
            }
        }
    }

    private fun toggleAudioPlayback(onStateChanged: (Boolean) -> Unit) {
        val file = audioFile
        if (file == null || !file.exists()) {
            Toast.makeText(this, "File audio non disponibile", Toast.LENGTH_SHORT).show()
            onStateChanged(false)
            return
        }

        try {
            val player = activeMediaPlayer
            if (player != null) {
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
            } else {
                val newPlayer = android.media.MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    prepare()
                    setOnCompletionListener { finished ->
                        // Back to the start: the progress bar hides and Play restarts the audio.
                        finished.seekTo(0)
                        onStateChanged(false)
                    }
                    start()
                }
                activeMediaPlayer = newPlayer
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
        audioFile?.let { outState.putString(KEY_AUDIO_PATH, it.absolutePath) }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        } catch (e: Exception) {}
        activeMediaPlayer = null

        // Closed for good (not a rotation): the audio is no longer needed, unless the service is
        // still transcribing it. In that case the orphan cleanup deletes it later.
        val state = TranscriptionService.state.value
        if (isFinishing && (state is TranscriptionState.Success || state is TranscriptionState.Error)) {
            audioFile?.delete()
        }
    }

    private fun startTranscriptionService(uri: Uri) {
        // The copy runs off the main thread so the sheet appears at once, and in a scope that
        // outlives the activity so a rotation during the copy does not lose the audio.
        val appContext = applicationContext
        val resolver = contentResolver
        importScope.launch {
            SharedAudioImporter.deleteOrphans(appContext.cacheDir)
            val cacheFile = try {
                val target = SharedAudioImporter.cacheFileFor(appContext.cacheDir, resolver.getType(uri))
                audioFile = target
                SharedAudioImporter.import(resolver, uri, target)
            } catch (e: Exception) {
                android.util.Log.e("TransparentShareActivity", "Cannot read the shared audio", e)
                TranscriptionService.reportImportFailure("Impossibile leggere il file audio")
                return@launch
            }

            val intent = Intent(appContext, TranscriptionService::class.java).apply {
                action = TranscriptionService.ACTION_START
                putExtra(TranscriptionService.EXTRA_AUDIO_PATH, cacheFile.absolutePath)
            }
            try {
                withContext(Dispatchers.Main) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        appContext.startForegroundService(intent)
                    } else {
                        appContext.startService(intent)
                    }
                }
            } catch (e: Exception) {
                // e.g. the sheet was closed during the copy and the app is no longer in the foreground.
                android.util.Log.e("TransparentShareActivity", "Cannot start the transcription", e)
                cacheFile.delete()
                TranscriptionService.reportImportFailure("Impossibile avviare la trascrizione")
            }
        }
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
