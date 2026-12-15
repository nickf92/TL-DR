package it.tldl.app.ui

import it.tldl.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VoiceOverOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import it.tldl.app.ui.theme.TLDLTheme
import kotlinx.coroutines.launch

/** The audio player of the sheet: its state and what to do on Play and on a seek. */
data class SheetPlayback(
    val isAvailable: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptionBottomSheet(
    /** Where the audio comes from, such as "Vocale da WhatsApp": see [sheetTitle]. */
    title: String,
    uiState: SheetUiState,
    playback: SheetPlayback,
    onCopyClick: (String) -> Unit,
    onShareClick: (String) -> Unit,
    onDismiss: () -> Unit,
    onCancelClick: () -> Unit,
    onChooseModel: () -> Unit = {},
    onPlayAudioClick: () -> Unit = {},
    /** Moves the playback to the given position, in ms. */
    onSeekAudio: (Long) -> Unit = {},
    onOpenApp: () -> Unit = {}
) {
    var isAppOpened by remember { mutableStateOf(false) }
    val openAppLabel = stringResource(R.string.action_open_app)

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
                    .clickable(onClickLabel = openAppLabel) {
                        if (!isAppOpened) {
                            isAppOpened = true
                            onOpenApp()
                        }
                    }
                    // Screen readers cannot drag the handle up: the same move as an action.
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(openAppLabel) {
                                if (!isAppOpened) {
                                    isAppOpened = true
                                    onOpenApp()
                                }
                                true
                            }
                        )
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
        TranscriptionSheetContent(
            title = title,
            uiState = uiState,
            playback = playback,
            onCopyClick = onCopyClick,
            onShareClick = onShareClick,
            onClose = onDismiss,
            onCancelClick = onCancelClick,
            onChooseModel = onChooseModel,
            onPlayAudioClick = onPlayAudioClick,
            onSeekAudio = onSeekAudio,
            modifier = Modifier.nestedScroll(nestedScrollConnection)
        )
    }
}

/** What the sheet holds below its handle: a screen for each [SheetUiState]. */
@Composable
fun TranscriptionSheetContent(
    title: String,
    uiState: SheetUiState,
    playback: SheetPlayback,
    onCopyClick: (String) -> Unit,
    onShareClick: (String) -> Unit,
    onClose: () -> Unit,
    onCancelClick: () -> Unit,
    onChooseModel: () -> Unit,
    onPlayAudioClick: () -> Unit,
    onSeekAudio: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Under the title; null shows the length of the audio once known. */
    subtitle: String? = null,
    /** Offered under a result, e.g. for a saved transcription; null hides it. */
    onDelete: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val copiedText = stringResource(R.string.text_copied)
    val coroutineScope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Which voice message this is: the app it came from and, once known, its length.
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(text = title, style = MaterialTheme.typography.titleLarge)
                val shownSubtitle = subtitle ?: playback.durationMs.takeIf { it > 0 }?.let(::formatPlaybackTime)
                if (shownSubtitle != null) {
                    Text(
                        text = shownSubtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = uiState,
                // A new screen only when the kind of state changes, not at every bit of progress.
                contentKey = { it::class },
                transitionSpec = {
                    (fadeIn(animationSpec = spring(stiffness = Spring.StiffnessLow)) +
                     slideInVertically(initialOffsetY = { 40 }, animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy))) togetherWith
                    (fadeOut(animationSpec = tween(150)) + slideOutVertically(targetOffsetY = { -40 }))
                },
                label = "contentStateTransition"
            ) { state ->
                when (state) {
                    SheetUiState.Waiting -> ProgressScreen(
                        label = stringResource(R.string.sheet_waiting),
                        percent = null,
                        partialText = "",
                        onCancelClick = onCancelClick
                    )
                    SheetUiState.Preparing -> ProgressScreen(
                        label = stringResource(R.string.sheet_preparing),
                        percent = null,
                        partialText = "",
                        onCancelClick = onCancelClick
                    )
                    is SheetUiState.Transcribing -> ProgressScreen(
                        label = stringResource(R.string.sheet_transcribing),
                        percent = state.percent,
                        partialText = state.partialText,
                        onCancelClick = onCancelClick
                    )
                    is SheetUiState.Done -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TextCard(state.text, MaterialTheme.colorScheme.onSurface, rememberScrollState())

                        PlayerRow(playback, onPlayAudioClick, onSeekAudio)

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onShareClick(state.text) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_share))
                            }

                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onCopyClick(state.text)
                                    if (!systemConfirmsCopy()) {
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(copiedText)
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_copy))
                            }
                        }
                    }
                    SheetUiState.NoSpeech -> MessageScreen(
                        icon = Icons.Default.VoiceOverOff,
                        title = stringResource(R.string.sheet_no_speech_title),
                        body = stringResource(if (playback.isAvailable) R.string.sheet_no_speech_body_listen else R.string.sheet_no_speech_body),
                        playback = playback,
                        onPlayAudioClick = onPlayAudioClick,
                        onSeekAudio = onSeekAudio,
                        onClose = onClose
                    )
                    SheetUiState.NoModel -> MessageScreen(
                        icon = Icons.Default.Download,
                        title = stringResource(R.string.sheet_no_model_title),
                        body = stringResource(R.string.sheet_no_model_body),
                        playback = SheetPlayback(),
                        onPlayAudioClick = onPlayAudioClick,
                        onSeekAudio = onSeekAudio,
                        onClose = onClose,
                        primaryAction = stringResource(R.string.action_choose_model) to onChooseModel
                    )
                    is SheetUiState.Failed -> MessageScreen(
                        icon = Icons.Default.ErrorOutline,
                        title = stringResource(R.string.sheet_failed_title),
                        body = state.message,
                        playback = playback,
                        onPlayAudioClick = onPlayAudioClick,
                        onSeekAudio = onSeekAudio,
                        onClose = onClose,
                        isError = true
                    )
                    SheetUiState.Cancelled -> MessageScreen(
                        icon = null,
                        title = stringResource(R.string.sheet_cancelled_title),
                        body = null,
                        playback = SheetPlayback(),
                        onPlayAudioClick = onPlayAudioClick,
                        onSeekAudio = onSeekAudio,
                        onClose = onClose
                    )
                }
            }

            if (onDelete != null && uiState.isFinal) {
                TextButton(onClick = onDelete, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_delete))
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

/** A transcription under way: [percent] null while nothing can be measured yet. */
@Composable
private fun ProgressScreen(
    label: String,
    percent: Int?,
    partialText: String,
    onCancelClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (percent != null) {
                Text(stringResource(R.string.sheet_percent, percent), style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (percent == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            val animatedProgress by animateFloatAsState(
                targetValue = percent / 100f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "progressAnimation"
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // The words so far, while the rest comes in: the newest stay in sight.
        if (partialText.isNotBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            val scrollState = rememberScrollState()
            LaunchedEffect(partialText) { scrollState.animateScrollTo(scrollState.maxValue) }
            TextCard(partialText, MaterialTheme.colorScheme.onSurfaceVariant, scrollState, selectable = false)
        }

        Spacer(modifier = Modifier.height(16.dp))
        TextButton(onClick = onCancelClick) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

/** A result that is not a text: what happened, the audio when it is there, and the way out. */
@Composable
private fun MessageScreen(
    icon: ImageVector?,
    title: String,
    body: String?,
    playback: SheetPlayback,
    onPlayAudioClick: () -> Unit,
    onSeekAudio: (Long) -> Unit,
    onClose: () -> Unit,
    primaryAction: Pair<String, () -> Unit>? = null,
    isError: Boolean = false,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
        Text(text = title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        PlayerRow(playback, onPlayAudioClick, onSeekAudio)

        Spacer(modifier = Modifier.height(20.dp))
        if (primaryAction != null) {
            Button(onClick = primaryAction.second, modifier = Modifier.fillMaxWidth()) {
                Text(primaryAction.first)
            }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_close))
            }
        } else {
            OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_close))
            }
        }
    }
}

/** The text of a transcription, in a card that scrolls when it is long. */
@Composable
private fun TextCard(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    scrollState: ScrollState,
    selectable: Boolean = true,
) {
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
                .verticalScroll(scrollState)
                .padding(16.dp)
        ) {
            val content = @Composable {
                Text(text = text, style = MaterialTheme.typography.bodyLarge, color = color)
            }
            if (selectable) SelectionContainer { content() } else content()
        }
    }
}

/** Play or pause, the position in the audio and its length, when the audio is there. */
@Composable
private fun PlayerRow(
    playback: SheetPlayback,
    onPlayAudioClick: () -> Unit,
    onSeekAudio: (Long) -> Unit,
) {
    if (!playback.isAvailable) return
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalIconButton(onClick = onPlayAudioClick) {
            Icon(
                imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(if (playback.isPlaying) R.string.player_pause else R.string.player_play)
            )
        }
        Spacer(Modifier.width(8.dp))
        // While dragging, the thumb follows the finger; the audio moves on release.
        var dragFraction by remember { mutableStateOf<Float?>(null) }
        val positionLabel = stringResource(R.string.player_position)
        val shownFraction = dragFraction ?: playbackFraction(playback.positionMs, playback.durationMs)
        Slider(
            value = shownFraction,
            onValueChange = { dragFraction = it },
            onValueChangeFinished = {
                dragFraction?.let { onSeekAudio(seekPositionMs(it, playback.durationMs)) }
                dragFraction = null
            },
            enabled = playback.durationMs > 0,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = positionLabel
                    stateDescription = playbackStateDescription(
                        dragFraction?.let { seekPositionMs(it, playback.durationMs) } ?: playback.positionMs,
                        playback.durationMs
                    )
                }
        )
        Spacer(Modifier.width(8.dp))
        val shownPositionMs = dragFraction?.let { seekPositionMs(it, playback.durationMs) } ?: playback.positionMs
        Text(
            text = stringResource(R.string.player_time, formatPlaybackTime(shownPositionMs), formatPlaybackTime(playback.durationMs)),
            // Fixed-width digits: the text does not jitter while the audio plays.
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
        )
    }
}

/** The sheet's title: the app that shared the audio, when known. */
internal fun sheetTitle(sourceApp: String?): String =
    sourceApp?.takeIf { it.isNotBlank() }?.let { "Vocale da $it" } ?: "Vocale"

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

/** A length read aloud: "47 secondi", "1 minuto e 5 secondi". */
internal fun spokenDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0) / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val secondsText = if (seconds == 1L) "1 secondo" else "$seconds secondi"
    if (minutes == 0L) return secondsText
    val minutesText = if (minutes == 1L) "1 minuto" else "$minutes minuti"
    return if (seconds == 0L) minutesText else "$minutesText e $secondsText"
}

/** What a screen reader says for the playback slider: "12 secondi di 47 secondi". */
internal fun playbackStateDescription(positionMs: Long, durationMs: Long): String =
    "${spokenDuration(positionMs)} di ${spokenDuration(durationMs)}"

private const val PREVIEW_TEXT =
    "Ciao! Domani alle sei non riesco a passare a prendere i bambini, ho una riunione che si allunga. Riesci ad andare tu?"
private val PREVIEW_AUDIO = SheetPlayback(isAvailable = true, positionMs = 12_000, durationMs = 47_000)

@Composable
private fun SheetPreview(uiState: SheetUiState, playback: SheetPlayback = PREVIEW_AUDIO) {
    TLDLTheme(dynamicColor = false) {
        Surface {
            TranscriptionSheetContent(
                title = sheetTitle("WhatsApp"),
                uiState = uiState,
                playback = playback,
                onCopyClick = {}, onShareClick = {}, onClose = {}, onCancelClick = {},
                onChooseModel = {}, onPlayAudioClick = {}, onSeekAudio = {}
            )
        }
    }
}

@Preview(name = "In attesa") @Composable private fun WaitingPreview() = SheetPreview(SheetUiState.Waiting)
@Preview(name = "Preparazione") @Composable private fun PreparingPreview() = SheetPreview(SheetUiState.Preparing)
@Preview(name = "Trascrizione") @Composable private fun TranscribingPreview() =
    SheetPreview(SheetUiState.Transcribing(42, "Ciao! Domani alle sei non riesco a passare"))
@Preview(name = "Completata") @Composable private fun DonePreview() = SheetPreview(SheetUiState.Done(PREVIEW_TEXT))
@Preview(name = "Nessun parlato") @Composable private fun NoSpeechPreview() = SheetPreview(SheetUiState.NoSpeech)
@Preview(name = "Nessun modello") @Composable private fun NoModelPreview() = SheetPreview(SheetUiState.NoModel)
@Preview(name = "Errore") @Composable private fun FailedPreview() =
    SheetPreview(SheetUiState.Failed("Impossibile leggere il file audio"), SheetPlayback())
