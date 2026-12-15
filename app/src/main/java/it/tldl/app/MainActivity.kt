package it.tldl.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import it.tldl.app.core.database.TranscriptionEntity
import it.tldl.app.core.stt.ModelInfo
import it.tldl.app.core.stt.TRANSCRIPTION_LANGUAGES
import it.tldl.app.ui.EmptyHistory
import it.tldl.app.ui.HistoryItemCard
import it.tldl.app.ui.HistoryOffRow
import it.tldl.app.ui.HistoryProblemCard
import it.tldl.app.ui.HomeNotice
import it.tldl.app.ui.ModelItemState
import it.tldl.app.ui.WelcomeCard
import it.tldl.app.ui.homeNotice
import it.tldl.app.ui.visibleHistory
import it.tldl.app.ui.SettingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    companion object {
        val DOUBLE_SPACE_REGEX = Regex("\\s+")
        /** Opens the settings, where the models are, instead of the history. */
        const val EXTRA_OPEN_SETTINGS = "open_settings"
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted -> 
        if (!isGranted) {
            Toast.makeText(this, "Permesso notifiche negato", Toast.LENGTH_LONG).show()
        }
    }

    /** The previous run crashed: show the report, ready to copy and send. */
    private fun showCrashReport(report: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle("L'app si è chiusa per un errore")
            .setMessage(report)
            .setPositiveButton("Copia") { _, _ ->
                val clipboard = getSystemService(android.content.ClipboardManager::class.java)
                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Errore TL;DL", report))
                Toast.makeText(this, "Errore copiato negli appunti", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Chiudi", null)
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Shared audio left in the cache by a sheet closed mid-transcription or a killed process.
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            it.tldl.app.core.audio.SharedAudioImporter.deleteOrphans(cacheDir)
        }

        CrashLog.take(this)?.let { showCrashReport(it) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            it.tldl.app.ui.theme.TLDLTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(openSettings = intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: SettingsViewModel = viewModel(), openSettings: Boolean = false) {
    var isSettingsOpen by remember { mutableStateOf(openSettings) }
    val historyItems by viewModel.historyItems.collectAsState()
    var isMenuOpen by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = isSettingsOpen) {
        isSettingsOpen = false
    }

    if (isSettingsOpen) {
        SettingsScreen(
            viewModel = viewModel,
            onBackClick = { isSettingsOpen = false }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("TL;DL") },
                    actions = {
                        IconButton(onClick = { isSettingsOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Impostazioni"
                            )
                        }
                        if (historyItems.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { isMenuOpen = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Altre azioni")
                                }
                                DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Elimina tutto") },
                                        onClick = {
                                            isMenuOpen = false
                                            showClearHistoryDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                HistoryScreen(
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    showClearHistoryDialog = showClearHistoryDialog,
                    onClearHistoryDialogClosed = { showClearHistoryDialog = false },
                    onNavigateToSettings = { isSettingsOpen = true }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit
) {
    val transcriptionModels by viewModel.transcriptionModels.collectAsState()
    val cleaningModels by viewModel.cleaningModels.collectAsState()
    val selectedCleanerId by viewModel.selectedTextCleanerId.collectAsState()
    val availableRam by viewModel.availableRam.collectAsState()
    val isCleanerEnabled by viewModel.isTextCleanerEnabled.collectAsState()
    val isHistoryOptIn by viewModel.isHistoryOptInEnabled.collectAsState()
    val transcriptionLanguage by viewModel.transcriptionLanguage.collectAsState()
    val context = LocalContext.current
    var showDisableHistoryDialog by remember { mutableStateOf(false) }

    // Turning the history off with transcriptions saved: the user decides what happens to them.
    if (showDisableHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showDisableHistoryDialog = false },
            title = { Text("Disattivare la cronologia?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Sul telefono ci sono trascrizioni salvate e cifrate. Puoi eliminarle per sempre, insieme alla loro chiave, oppure conservarle nascoste: torneranno visibili se riattivi la cronologia.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.disableHistory(deleteSaved = true)
                        showDisableHistoryDialog = false
                        Toast.makeText(context, "Cronologia salvata eliminata", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Elimina cronologia salvata") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.disableHistory(deleteSaved = false)
                    showDisableHistoryDialog = false
                }) { Text("Conserva (nascosta)") }
            }
        )
    }

    val onDownload = remember(viewModel) { { info: ModelInfo -> viewModel.downloadModel(info) } }
    val onSelectSTT = remember(viewModel) { { id: String -> viewModel.selectModel(id) } }
    val onSelectCleaner = remember(viewModel) { { id: String -> viewModel.selectTextCleaner(id) } }
    val onDelete = remember(viewModel) { { id: String -> viewModel.deleteModel(id) } }

    var modelToDelete by remember { mutableStateOf<ModelInfo?>(null) }

    modelToDelete?.let { model ->
        AlertDialog(
            onDismissRequest = { modelToDelete = null },
            icon = {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text("Eliminare il Modello ${model.name}?", fontWeight = FontWeight.Bold)
            },
            text = {
                Text("Il file del modello verrà rimosso dal dispositivo. Per utilizzarlo di nuovo in futuro dovrai scaricarlo nuovamente.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(model.id)
                        modelToDelete = null
                        Toast.makeText(context, "Modello eliminato", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Elimina Modello")
                }
            },
            dismissButton = {
                TextButton(onClick = { modelToDelete = null }) {
                    Text("Annulla")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        text = "Impostazioni & Modelli IA",
                        fontWeight = FontWeight.Bold
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Torna alla Cronologia"
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // RAM METRIC BANNER
            item(key = "ram_header") {
                val ramPercentage = (availableRam.toFloat() / 4096f).coerceIn(0.1f, 1f)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Memory,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Memoria RAM Disponibile nel Dispositivo",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${availableRam} MB liberi",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { ramPercentage },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    }
                }
            }

            // POST-PROCESSING SWITCH
            item(key = "cleaner_switch") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = isCleanerEnabled,
                                onValueChange = { viewModel.toggleTextCleaner(it) },
                                role = Role.Switch
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Post-Processing Pulizia Testo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Ripristina punteggiatura e rimuove intercalari automaticamente.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = isCleanerEnabled,
                            onCheckedChange = null
                        )
                    }
                }
            }

            // TRANSCRIPTION LANGUAGE
            item(key = "transcription_language") {
                var isLanguageMenuOpen by remember { mutableStateOf(false) }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lingua di Trascrizione", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "La pulizia del testo si applica solo all'italiano.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box {
                            OutlinedButton(onClick = { isLanguageMenuOpen = true }) {
                                Text(
                                    TRANSCRIPTION_LANGUAGES.firstOrNull { it.first == transcriptionLanguage }?.second
                                        ?: transcriptionLanguage
                                )
                            }
                            DropdownMenu(
                                expanded = isLanguageMenuOpen,
                                onDismissRequest = { isLanguageMenuOpen = false }
                            ) {
                                TRANSCRIPTION_LANGUAGES.forEach { (code, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            viewModel.setTranscriptionLanguage(code)
                                            isLanguageMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // HISTORY OPT-IN SWITCH
            item(key = "history_opt_in_switch") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = isHistoryOptIn,
                                onValueChange = { enabled ->
                                    if (!enabled && viewModel.hasSavedHistory()) showDisableHistoryDialog = true
                                    else viewModel.toggleHistoryOptIn(enabled)
                                },
                                role = Role.Switch
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Salvataggio Cronologia Trascrizioni", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Mantiene uno storico cifrato in locale delle trascrizioni eseguite.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = isHistoryOptIn,
                            onCheckedChange = null
                        )
                    }
                }
            }

            // SECTION 1: TRASCRIZIONE STT
            item(key = "header_stt") {
                Text(
                    text = "1. Modelli Trascrizione Vocale (STT)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            items(
                items = transcriptionModels,
                key = { it.info.id },
                contentType = { "model_item" }
            ) { modelState ->
                ModelItem(
                    state = modelState,
                    onDownloadClick = onDownload,
                    onSelectClick = onSelectSTT,
                    onDeleteClick = { id ->
                        val info = transcriptionModels.find { it.info.id == id }?.info
                        if (info != null) {
                            modelToDelete = info
                        } else {
                            onDelete(id)
                        }
                    }
                )
            }

            // SECTION 2: PULIZIA TESTO & PUNTEGGIATURA
            item(key = "header_cleaner") {
                Text(
                    text = "2. Pulizia Testo",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            // Default Rule-based option
            item(key = "rules_cleaner") {
                val isRulesSelected = selectedCleanerId == "rules"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Engine Euristico a Regole (Integrato)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Leggerissimo e immediato. Rimuove esitazioni (ehm, mmm) e formatta frasi.", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                            if (isRulesSelected) {
                                SuggestionChip(
                                    onClick = {},
                                    label = { Text("Attivo") },
                                    icon = { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        labelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                )
                            }
                        }

                        if (!isRulesSelected) {
                            OutlinedButton(onClick = { onSelectCleaner("rules") }) {
                                Text("Usa")
                            }
                        }
                    }
                }
            }

            items(
                items = cleaningModels,
                key = { it.info.id },
                contentType = { "model_item" }
            ) { modelState ->
                ModelItem(
                    state = modelState,
                    onDownloadClick = onDownload,
                    onSelectClick = onSelectCleaner,
                    onDeleteClick = onDelete
                )
            }
        }
    }
}

@Composable
fun ModelItem(
    state: ModelItemState,
    onDownloadClick: (ModelInfo) -> Unit,
    onSelectClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit
) {
    val model = state.info

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(model.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Dimensioni: ${model.sizeMb} MB | RAM richiesta: ${model.ramRequiredMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.isSelected) {
                        AssistChip(
                            onClick = { },
                            label = { Text("In Uso") },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                labelColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = { onDeleteClick(model.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Elimina", tint = MaterialTheme.colorScheme.error)
                        }
                    } else if (state.isDownloaded) {
                        OutlinedButton(onClick = { onSelectClick(model.id) }) {
                            Text("Usa")
                        }
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = { onDeleteClick(model.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Elimina", tint = MaterialTheme.colorScheme.error)
                        }
                    } else if (state.isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp
                        )
                    } else {
                        IconButton(onClick = { onDownloadClick(model) }) {
                            Icon(Icons.Default.Download, contentDescription = "Scarica", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // STATUS CHIPS ROW
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (model.isIdealCap && !state.isSelected) {
                    SuggestionChip(
                        onClick = {},
                        label = { Text("Consigliato") },
                        icon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
                if (state.isSafe) {
                    SuggestionChip(
                        onClick = {},
                        label = { Text("RAM OK") },
                        icon = { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            labelColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    )
                } else {
                    SuggestionChip(
                        onClick = {},
                        label = { Text("RAM Elevata") },
                        icon = { Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            labelColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    )
                }
            }

            if (state.isDownloading) {
                Spacer(Modifier.height(8.dp))
                val progressNormalized = (state.downloadProgress / 100f).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progressNormalized },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.error != null) {
                Spacer(Modifier.height(4.dp))
                Text(state.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun HistoryScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    /** Asked from the top bar's menu: confirm before deleting every transcription. */
    showClearHistoryDialog: Boolean,
    onClearHistoryDialogClosed: () -> Unit,
    onNavigateToSettings: () -> Unit = {}
) {
    val historyItems by viewModel.historyItems.collectAsState()
    val isHistoryOptIn by viewModel.isHistoryOptInEnabled.collectAsState()
    val hasActiveSTTModel by viewModel.hasActiveSTTModel.collectAsState()
    val historyAvailability by viewModel.historyAvailability.collectAsState()
    var showResetHistoryDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedDetailItem by remember { mutableStateOf<TranscriptionEntity?>(null) }
    // Deleted from the list but still undoable from the snackbar.
    var pendingDeletes by remember { mutableStateOf(emptySet<Long>()) }
    val coroutineScope = rememberCoroutineScope()
    val nowMs = remember(historyItems) { System.currentTimeMillis() }

    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val filteredItems = remember(historyItems, searchQuery, pendingDeletes) {
        visibleHistory(historyItems, searchQuery, pendingDeletes)
    }
    val notice = homeNotice(hasActiveSTTModel, isHistoryOptIn, historyAvailability)

    /** Hides [item] at once and deletes it when the snackbar goes without an undo. */
    fun deleteWithUndo(item: TranscriptionEntity) {
        pendingDeletes = pendingDeletes + item.id
        coroutineScope.launch {
            var undone = false
            try {
                undone = snackbarHostState.showSnackbar(
                    message = "Trascrizione eliminata",
                    actionLabel = "Annulla",
                    duration = SnackbarDuration.Short
                ) == SnackbarResult.ActionPerformed
            } finally {
                // Also when the screen goes away first: no undo was asked for.
                if (undone) pendingDeletes = pendingDeletes - item.id
                else viewModel.deleteHistoryItem(item.id)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadHistory()
        viewModel.refreshModels()
    }

    if (showResetHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showResetHistoryDialog = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Ricominciare da zero?", fontWeight = FontWeight.Bold) },
            text = {
                Text("La cronologia salvata non si può più decifrare e verrà eliminata per sempre, insieme alla sua chiave. Le nuove trascrizioni verranno salvate in una cronologia cifrata nuova.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetUnreadableHistory()
                        showResetHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Elimina e ricomincia") }
            },
            dismissButton = {
                TextButton(onClick = { showResetHistoryDialog = false }) { Text("Annulla") }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = onClearHistoryDialogClosed,
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text("Svuotare la Cronologia?", fontWeight = FontWeight.Bold)
            },
            text = {
                Text("Sei sicuro di voler eliminare tutte le trascrizioni salvate? Questa azione non può essere annullata.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearHistory()
                        onClearHistoryDialogClosed()
                        Toast.makeText(context, "Cronologia svuotata", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Elimina Tutto")
                }
            },
            dismissButton = {
                TextButton(onClick = onClearHistoryDialogClosed) {
                    Text("Annulla")
                }
            }
        )
    }

    selectedDetailItem?.let { item ->
        val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
        val formattedDate = remember(item.timestampMs) { dateFormat.format(Date(item.timestampMs)) }
        val wordCount = remember(item.transcribedText) {
            if (item.transcribedText.isBlank()) 0
            else item.transcribedText.trim().split(MainActivity.DOUBLE_SPACE_REGEX).size
        }
        val charCount = remember(item.transcribedText) { item.transcribedText.length }

        AlertDialog(
            onDismissRequest = { selectedDetailItem = null },
            icon = {
                Icon(
                    Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Trascrizione Vocale",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SuggestionChip(
                            onClick = {},
                            label = { Text("$wordCount parole") },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(Modifier.width(8.dp))
                        SuggestionChip(
                            onClick = {},
                            label = { Text("$charCount caratteri") },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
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
                            SelectionContainer {
                                Text(
                                    text = item.transcribedText.ifEmpty { "Nessun testo presente." },
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // ACTION ROW 1: Copia e Condividi (Equal Weight)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val sendIntent = android.content.Intent().apply {
                                    action = android.content.Intent.ACTION_SEND
                                    putExtra(android.content.Intent.EXTRA_TEXT, item.transcribedText)
                                    type = "text/plain"
                                }
                                context.startActivity(android.content.Intent.createChooser(sendIntent, "Condividi trascrizione"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Condividi")
                        }

                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Trascrizione Vocale", item.transcribedText)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Testo copiato negli appunti!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copia")
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // ACTION ROW 2: Elimina (Destructive) e Chiudi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                viewModel.deleteHistoryItem(item.id)
                                selectedDetailItem = null
                                Toast.makeText(context, "Trascrizione eliminata", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Elimina")
                        }

                        TextButton(onClick = { selectedDetailItem = null }) {
                            Text("Chiudi")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = null
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // One notice at a time, the most important: never a pile of banners.
        when (notice) {
            HomeNotice.NO_MODEL -> WelcomeCard(onChooseModel = onNavigateToSettings, modifier = Modifier.padding(bottom = 16.dp))
            HomeNotice.HISTORY_UNREADABLE, HomeNotice.HISTORY_UNAVAILABLE -> HistoryProblemCard(
                keyLost = notice == HomeNotice.HISTORY_UNREADABLE,
                onReset = { showResetHistoryDialog = true },
                onRetry = { viewModel.loadHistory() },
                modifier = Modifier.padding(bottom = 16.dp)
            )
            HomeNotice.HISTORY_OFF -> HistoryOffRow(
                onEnable = { viewModel.toggleHistoryOptIn(true) },
                modifier = Modifier.padding(bottom = 8.dp)
            )
            HomeNotice.NONE -> {}
        }

        // Searching needs something to search in.
        if (historyItems.isNotEmpty()) OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Cerca nelle trascrizioni...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Cerca") },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Cancella ricerca")
                    }
                }
            } else null,
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() })
        )

        Spacer(Modifier.height(12.dp))

        if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (searchQuery.isNotBlank()) {
                    Text(
                        text = "Nessun risultato per \"$searchQuery\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (notice == HomeNotice.NONE || notice == HomeNotice.HISTORY_OFF) {
                    // The other notices already say why the list is empty, or how to start.
                    EmptyHistory()
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(
                    items = filteredItems,
                    key = { it.id }
                ) { item ->
                    HistoryItemCard(
                        item = item,
                        nowMs = nowMs,
                        onItemClick = { selectedDetailItem = it },
                        onCopyClick = { text ->
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Trascrizione", text)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Testo copiato!", Toast.LENGTH_SHORT).show()
                        },
                        onDeleteClick = { deleteWithUndo(it) }
                    )
                }
            }
        }
    }
}
