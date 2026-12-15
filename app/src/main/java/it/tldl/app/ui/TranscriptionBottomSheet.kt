package it.tldl.app.ui

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import it.tldl.app.core.stt.LocalTextCleaner
import it.tldl.app.core.stt.ModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptionBottomSheet(
    progressPercent: Int,
    transcribedText: String,
    isFinished: Boolean,
    isPlayingAudio: Boolean = false,
    onCopyClick: (String) -> Unit,
    onShareClick: (String) -> Unit,
    onDismiss: () -> Unit,
    onCancelClick: () -> Unit,
    onGoToSettings: () -> Unit = {},
    onPlayAudioClick: () -> Unit = {},
    onOpenApp: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val modelManager = remember { ModelManager(context) }
    var isCleaned by remember { mutableStateOf(false) }
    val textCleaner = remember { LocalTextCleaner(modelManager) }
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

    // The pipeline already cleans the text when the cleaner is enabled: don't offer a second pass.
    val isCleanedByPipeline = remember { modelManager.isTextCleanerEnabled() }
    var cleanedText by remember(transcribedText) { mutableStateOf<String?>(null) }
    val displayText = if (isCleaned) cleanedText ?: transcribedText else transcribedText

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
                                text = "Elaborazione in corso ($progressPercent%) • $timerFormatted",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(onClick = onCancelClick) {
                                Text("Annulla", color = MaterialTheme.colorScheme.error)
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
                                        label = "textCleanTransition"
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

                            if (isPlayingAudio) {
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // UTILITY ROW: Text Cleaner & Audio Playback
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isCleanedByPipeline) {
                                    FilterChip(
                                        selected = isCleaned,
                                        onClick = {
                                            if (isCleaned) {
                                                isCleaned = false
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Testo originale ripristinato")
                                                }
                                            } else {
                                                val source = transcribedText
                                                coroutineScope.launch {
                                                    val cleaned = cleanedText ?: withContext(Dispatchers.Default) {
                                                        textCleaner.cleanText(source)
                                                    }.also { cleanedText = it }
                                                    isCleaned = true
                                                    snackbarHostState.showSnackbar(
                                                        if (cleaned == source) "Nessuna modifica necessaria" else "Pulizia applicata"
                                                    )
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        label = { Text(if (isCleaned) "Testo Pulito" else "Pulisci Testo") }
                                    )
                                } else {
                                    Spacer(Modifier.width(1.dp))
                                }

                                FilledTonalIconButton(onClick = onPlayAudioClick) {
                                    Icon(
                                        imageVector = if (isPlayingAudio) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlayingAudio) "Metti in pausa" else "Ascolta Audio"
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
