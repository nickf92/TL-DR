package it.tldl.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptionBottomSheet(
    progressPercent: Int,
    transcribedText: String,
    isFinished: Boolean,
    isPlayingAudio: Boolean = false,
    isAudioAvailable: Boolean = false,
    playbackPositionMs: Long = 0,
    playbackDurationMs: Long = 0,
    onCopyClick: (String) -> Unit,
    onShareClick: (String) -> Unit,
    onDismiss: () -> Unit,
    onCancelClick: () -> Unit,
    onGoToSettings: () -> Unit = {},
    onPlayAudioClick: () -> Unit = {},
    /** Moves the playback to the given position, in ms. */
    onSeekAudio: (Long) -> Unit = {},
    onOpenApp: () -> Unit = {},
    /** Waiting for the voice notes before it: no progress yet. */
    isQueued: Boolean = false,
    /** "Vocale 2 di 5" when several notes were shared, else null. */
    batchLabel: String? = null,
    /** Where the whole batch is, such as "2 completati · 3 in coda". */
    batchSummary: String? = null,
    /** Shows the previous or next note of the batch; null at either end. */
    onPreviousClick: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    /** Stops every unfinished note of the batch; null for a single note. */
    onCancelAllClick: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var elapsedTimeSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(isFinished) {
        if (!isFinished) {
            elapsedTimeSeconds = 0
            while (!isFinished) {
                kotlinx.coroutines.delay(1000)
                elapsedTimeSeconds++
            }
        }
    }

    val displayText = transcribedText

    val animatedProgress by animateFloatAsState(
        targetValue = progressPercent / 100f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "progressAnimation"
    )

    var isAppOpened by remember { mutableStateOf(false) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -35f && !isAppOpened) {
                    isAppOpened = true
                    onOpenApp()
                }
                return Offset.Zero
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!isAppOpened) {
                            isAppOpened = true
                            onOpenApp()
                        }
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount < -20f && !isAppOpened) {
                                isAppOpened = true
                                onOpenApp()
                            }
                        }
                    }
            ) {
                BottomSheetDefaults.DragHandle()
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(nestedScrollConnection)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "TL;DL Trascrizione Vocale",
                    style = MaterialTheme.typography.titleLarge
                )

                // Several voice notes shared at once: which one this is, and the others.
                if (batchLabel != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onPreviousClick?.invoke() }, enabled = onPreviousClick != null) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Vocale precedente")
                        }
                        Text(text = batchLabel, style = MaterialTheme.typography.titleSmall)
                        IconButton(onClick = { onNextClick?.invoke() }, enabled = onNextClick != null) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Vocale successivo")
                        }
                    }
                    if (batchSummary != null) {
                        Text(
                            text = batchSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                AnimatedContent(
                    targetState = Pair(isFinished, transcribedText.startsWith("Errore: Modello")),
                    transitionSpec = {
                        (fadeIn(animationSpec = spring(stiffness = Spring.StiffnessLow)) + 
                         slideInVertically(initialOffsetY = { 40 }, animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy))) togetherWith
                        (fadeOut(animationSpec = tween(150)) + slideOutVertically(targetOffsetY = { -40 }))
                    },
                    label = "contentStateTransition"
                ) { (finished, isModelError) ->
                    if (isModelError && finished) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Modello non trovato",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = "Per trascrivere devi prima scaricare un modello IA nelle impostazioni.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                            Button(
                                onClick = onGoToSettings,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Vai alle Impostazioni")
                            }
                        }
                    } else if (!finished) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val timerFormatted = String.format(java.util.Locale.getDefault(), "%02d:%02d", elapsedTimeSeconds / 60, elapsedTimeSeconds % 60)
                            Text(
                                text = if (isQueued) "In coda: aspetta i vocali prima di questo"
                                else "Elaborazione in corso ($progressPercent%) • $timerFormatted",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(onClick = onCancelClick) {
                                    Text("Annulla", color = MaterialTheme.colorScheme.error)
                                }
                                if (onCancelAllClick != null) {
                                    OutlinedButton(onClick = onCancelAllClick) {
                                        Text("Annulla tutti", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 120.dp, max = 360.dp)
                                    .padding(vertical = 8.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(16.dp)
                                ) {
                                    AnimatedContent(
                                        targetState = displayText,
                                        transitionSpec = {
                                            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(150))
                                        },
                                        label = "textTransition"
                                    ) { textToDisplay ->
                                        SelectionContainer {
                                            Text(
                                                text = textToDisplay.ifEmpty { "Nessun testo trascritto." },
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                        }
                                    }
                                }
                            }

                            // Where the playback is, and where to jump: shown whenever the audio is there.
                            if (isAudioAvailable) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // While dragging, the thumb follows the finger; the audio moves on release.
                                    var dragFraction by remember { mutableStateOf<Float?>(null) }
                                    val shownFraction = dragFraction ?: playbackFraction(playbackPositionMs, playbackDurationMs)
                                    Slider(
                                        value = shownFraction,
                                        onValueChange = { dragFraction = it },
                                        onValueChangeFinished = {
                                            dragFraction?.let { onSeekAudio(seekPositionMs(it, playbackDurationMs)) }
                                            dragFraction = null
                                        },
                                        enabled = playbackDurationMs > 0,
                                        modifier = Modifier
                                            .weight(1f)
                                            .semantics { contentDescription = "Posizione nell'audio" }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    val shownPositionMs = dragFraction?.let { seekPositionMs(it, playbackDurationMs) } ?: playbackPositionMs
                                    Text(
                                        text = "${formatPlaybackTime(shownPositionMs)} / ${formatPlaybackTime(playbackDurationMs)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // PRIMARY ACTION ROW: Condividi & Copia
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // The original audio, while this sheet still owns it.
                                if (isAudioAvailable) {
                                    FilledTonalIconButton(onClick = onPlayAudioClick) {
                                        Icon(
                                            imageVector = if (isPlayingAudio) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlayingAudio) "Metti in pausa" else "Ascolta Audio"
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onShareClick(displayText) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Condividi")
                                }

                                Button(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onCopyClick(displayText)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Testo copiato negli appunti!")
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copia")
                                }
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        }
    }
}

/** Share of the audio already played, in 0..1. */
internal fun playbackFraction(positionMs: Long, durationMs: Long): Float =
    if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

/** The playback position for a [fraction] of the slider. */
internal fun seekPositionMs(fraction: Float, durationMs: Long): Long =
    if (durationMs <= 0) 0L else (fraction.coerceIn(0f, 1f) * durationMs).toLong()

/** "m:ss" for the playback position and length. */
internal fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    return String.format(java.util.Locale.ROOT, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}
