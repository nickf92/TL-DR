package it.tldl.app.ui

import it.tldl.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import it.tldl.app.core.stt.ModelInfo
import it.tldl.app.ui.theme.TLDLTheme
import java.util.Locale

/** "3,1 GB" or "850 MB": free memory as people read it. */
fun formatMemory(mb: Long): String =
    if (mb >= 1024) String.format(Locale.ITALIAN, "%.1f GB", mb / 1024.0) else "$mb MB"

/** Under a model's name: what it is good at and how much it downloads. */
fun modelSummary(info: ModelInfo): String =
    listOf(info.description, formatMemory(info.sizeMb)).filter { it.isNotBlank() }.joinToString(" · ")

/** Whether the model fits this phone, in words. */
fun modelFit(isSafe: Boolean): String = if (isSafe) "Adatto al tuo telefono" else "Potrebbe essere lento su questo telefono"

/** The title of a group of settings. */
@Composable
fun SettingsSection(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
    )
}

/** A setting turned on or off: the whole row toggles it. */
@Composable
fun SwitchSetting(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Switch)
    )
}

/** A setting with a value chosen elsewhere, e.g. in a dialog. */
@Composable
fun ValueSetting(title: String, value: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(value) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

/** A choice of one value out of a few, in a dialog: tapping one picks it and closes. */
@Composable
fun SingleChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onSelect(value) })
                            .padding(vertical = 12.dp)
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

/**
 * A model of the catalog: name, what it is good at, its size and whether it fits the phone,
 * with the one action it allows now (download, use, or delete).
 */
@Composable
fun ModelRow(
    state: ModelItemState,
    onDownloadClick: (ModelInfo) -> Unit,
    onSelectClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit,
) {
    val model = state.info
    ListItem(
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(model.name)
                if (model.isIdealCap) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.model_recommended),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        supportingContent = {
            Column {
                Text(modelSummary(model))
                when {
                    state.error != null -> Text(state.error, color = MaterialTheme.colorScheme.error)
                    state.isDownloading -> Text(stringResource(R.string.model_downloading, state.downloadProgress))
                    state.isSelected -> Text(stringResource(R.string.model_in_use), color = MaterialTheme.colorScheme.primary)
                    !state.isDownloaded -> Text(
                        modelFit(state.isSafe),
                        color = if (state.isSafe) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    state.isDownloading -> CircularProgressIndicator(
                        progress = { (state.downloadProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 3.dp
                    )
                    state.isDownloaded -> {
                        if (!state.isSelected) TextButton(onClick = { onSelectClick(model.id) }) { Text(stringResource(R.string.action_use)) }
                        IconButton(onClick = { onDeleteClick(model.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.model_delete, model.name))
                        }
                    }
                    else -> IconButton(onClick = { onDownloadClick(model) }) {
                        Icon(Icons.Default.Download, contentDescription = stringResource(R.string.model_download, model.name))
                    }
                }
            }
        }
    )
}

@Preview(name = "Modelli")
@Composable
private fun ModelRowsPreview() = TLDLTheme(dynamicColor = false) {
    Surface {
        Column {
            SettingsSection(stringResource(R.string.settings_section_models))
            ModelRow(ModelItemState(ModelInfo("a", "Whisper Base", 600, 150, description = "Multilingua, veloce", isIdealCap = true), isDownloaded = true, isSelected = true), {}, {}, {})
            ModelRow(ModelItemState(ModelInfo("b", "Whisper Small", 1200, 375, description = "Multilingua, più precisa"), isDownloaded = false, isDownloading = true, downloadProgress = 38), {}, {}, {})
            ModelRow(ModelItemState(ModelInfo("c", "Parakeet TDT v3", 1500, 671, description = "25 lingue europee, la più precisa"), isDownloaded = false, isSafe = false), {}, {}, {})
        }
    }
}
