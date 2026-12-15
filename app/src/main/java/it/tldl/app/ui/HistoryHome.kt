package it.tldl.app.ui

import it.tldl.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import it.tldl.app.core.database.HistoryAvailability
import it.tldl.app.core.database.TranscriptionEntity
import it.tldl.app.ui.theme.TLDLTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The one notice the home shows above the history, the most important first. */
enum class HomeNotice {
    /** No transcription model: nothing works until one is chosen. */
    NO_MODEL,
    /** The saved history can no longer be decrypted: the user decides what to do. */
    HISTORY_UNREADABLE,
    /** The phone's key store does not answer now: try again later. */
    HISTORY_UNAVAILABLE,
    /** Transcriptions are not saved. */
    HISTORY_OFF,
    NONE,
}

/** Which notice the home shows, given the model and the history settings. */
fun homeNotice(hasModel: Boolean, historyOptIn: Boolean, availability: HistoryAvailability): HomeNotice = when {
    !hasModel -> HomeNotice.NO_MODEL
    historyOptIn && availability == HistoryAvailability.KEY_LOST -> HomeNotice.HISTORY_UNREADABLE
    historyOptIn && availability != HistoryAvailability.AVAILABLE -> HomeNotice.HISTORY_UNAVAILABLE
    !historyOptIn -> HomeNotice.HISTORY_OFF
    else -> HomeNotice.NONE
}

/** The transcriptions to list: those matching [query], without those just deleted and still undoable. */
fun visibleHistory(items: List<TranscriptionEntity>, query: String, pendingDeletes: Set<Long>): List<TranscriptionEntity> =
    items.filter { item ->
        item.id !in pendingDeletes &&
            (query.isBlank() || item.transcribedText.contains(query, ignoreCase = true) ||
                item.fileName.contains(query, ignoreCase = true))
    }

private val ITALIAN = Locale.ITALIAN
private val TIME = DateTimeFormatter.ofPattern("HH:mm", ITALIAN)
private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", ITALIAN)
private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", ITALIAN)
private val DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", ITALIAN)

/**
 * When a transcription was made, as people say it: "Oggi 15:46", "Ieri 9:05",
 * "Lunedì 18:30" within the week, then "12 dic 15:46", and "12 dic 2025" in another year.
 */
fun historyDate(timestampMs: Long, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = Instant.ofEpochMilli(timestampMs).atZone(zone)
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val day: LocalDate = time.toLocalDate()
    val daysAgo = ChronoUnit.DAYS.between(day, today)
    val hour = time.format(TIME)
    return when {
        daysAgo == 0L -> "Oggi $hour"
        daysAgo == 1L -> "Ieri $hour"
        daysAgo in 2..6 -> "${time.format(WEEKDAY).replaceFirstChar { it.uppercase(ITALIAN) }} $hour"
        day.year == today.year -> "${time.format(DAY_MONTH)} $hour"
        else -> time.format(DAY_MONTH_YEAR)
    }
}

/** "0:47", "12:05": the length of the audio. */
fun historyDuration(seconds: Int): String =
    String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)

/** Under the date of an opened transcription: "0:47 · 82 parole". */
fun historyDetailSubtitle(durationSeconds: Int, text: String): String {
    val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    return listOfNotNull(
        historyDuration(durationSeconds).takeIf { durationSeconds > 0 },
        if (words == 1) "1 parola" else "$words parole",
    ).joinToString(" · ")
}

/** A saved transcription: tap to open it, copy its text, or delete it from the menu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryItemCard(
    item: TranscriptionEntity,
    nowMs: Long,
    onItemClick: (TranscriptionEntity) -> Unit,
    onCopyClick: (String) -> Unit,
    onDeleteClick: (TranscriptionEntity) -> Unit
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val date = remember(item.timestampMs, nowMs) { historyDate(item.timestampMs, nowMs) }
    val hasText = item.transcribedText.isNotBlank()

    Card(
        onClick = { onItemClick(item) },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (item.durationSeconds > 0) stringResource(R.string.history_item_meta, date, historyDuration(item.durationSeconds)) else date,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (hasText) {
                    IconButton(onClick = { onCopyClick(item.transcribedText) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.history_copy))
                    }
                }
                Box {
                    IconButton(onClick = { isMenuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            onClick = {
                                isMenuOpen = false
                                onDeleteClick(item)
                            }
                        )
                    }
                }
            }
            Text(
                text = if (hasText) item.transcribedText else stringResource(R.string.history_no_speech),
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = if (hasText) FontStyle.Normal else FontStyle.Italic,
                color = if (hasText) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
    }
}

/** First launch, or no model: what TL;DL does and the one step that is missing. */
@Composable
fun WelcomeCard(onChooseModel: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            listOf(
                stringResource(R.string.welcome_step_model),
                stringResource(R.string.welcome_step_share),
                stringResource(R.string.welcome_step_read),
            ).forEachIndexed { index, step ->
                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        stringResource(R.string.welcome_step_number, index + 1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(24.dp)
                    )
                    Text(step, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = onChooseModel, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_choose_model))
            }
        }
    }
}

/** Transcriptions are not saved: one quiet line, with the way to turn the history on. */
@Composable
fun HistoryOffRow(onEnable: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.history_off),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onEnable) { Text(stringResource(R.string.history_off_enable)) }
    }
}

/** The history saved on the phone cannot be read now, or ever again: what happened and what to do. */
@Composable
fun HistoryProblemCard(keyLost: Boolean, onReset: () -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(if (keyLost) R.string.history_key_lost_title else R.string.history_unavailable_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (keyLost) R.string.history_key_lost_body else R.string.history_unavailable_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.height(12.dp))
            if (keyLost) {
                Button(onClick = onReset) { Text(stringResource(R.string.history_reset)) }
            } else {
                Button(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
            }
        }
    }
}

/** No transcription yet, with a model ready: how to make the first one. */
@Composable
fun EmptyHistory(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.history_empty_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.welcome_step_share),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

private const val PREVIEW_NOW = 1_765_900_000_000L

@Preview(name = "Card")
@Composable
private fun HistoryItemCardPreview() = TLDLTheme(dynamicColor = false) {
    Surface {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HistoryItemCard(
                TranscriptionEntity(1, "Trascrizione Vocale", "Ciao! Domani alle sei non riesco a passare a prendere i bambini, ho una riunione che si allunga. Riesci ad andare tu? Poi ci sentiamo stasera.", PREVIEW_NOW, 47),
                PREVIEW_NOW, {}, {}, {}
            )
            HistoryItemCard(TranscriptionEntity(2, "audio.ogg", "", PREVIEW_NOW - 86_400_000, 3), PREVIEW_NOW, {}, {}, {})
        }
    }
}

@Preview(name = "Benvenuto")
@Composable
private fun WelcomePreview() = TLDLTheme(dynamicColor = false) { Surface { WelcomeCard({}, Modifier.padding(16.dp)) } }

@Preview(name = "Cronologia disattivata")
@Composable
private fun HistoryOffPreview() = TLDLTheme(dynamicColor = false) { Surface { HistoryOffRow({}, Modifier.padding(16.dp)) } }
