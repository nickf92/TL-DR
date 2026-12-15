package it.tldl.app

import androidx.compose.ui.res.stringResource
import android.Manifest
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import it.tldl.app.ui.copyText
import it.tldl.app.ui.EmptyHistory
import it.tldl.app.ui.HistoryItemCard
import it.tldl.app.ui.HistoryOffRow
import it.tldl.app.ui.HistoryProblemCard
import it.tldl.app.ui.HomeNotice
import it.tldl.app.core.service.TranscriptionState
import it.tldl.app.ui.ModelRow
import it.tldl.app.ui.SettingsSection
import it.tldl.app.ui.SingleChoiceDialog
import it.tldl.app.ui.SwitchSetting
import it.tldl.app.ui.ValueSetting
import it.tldl.app.ui.formatMemory
import it.tldl.app.ui.SheetPlayback
import it.tldl.app.ui.TranscriptionSheetContent
import it.tldl.app.ui.historyDate
import it.tldl.app.ui.historyDetailSubtitle
import it.tldl.app.ui.sheetUiState
import it.tldl.app.ui.WelcomeCard
import it.tldl.app.ui.Wordmark
import it.tldl.app.ui.homeNotice
import it.tldl.app.ui.visibleHistory
import it.tldl.app.ui.SettingsViewModel

class MainActivity : ComponentActivity() {

    companion object {
        /** Opens the settings, where the models are, instead of the history. */
        const val EXTRA_OPEN_SETTINGS = "open_settings"
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted -> 
        if (!isGranted) {
            Toast.makeText(this, R.string.notifications_denied, Toast.LENGTH_LONG).show()
        }
    }

    /** The previous run crashed: show the report, ready to copy and send. */
    private fun showCrashReport(report: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.crash_title)
            .setMessage(report)
            .setPositiveButton(R.string.action_copy) { _, _ ->
                if (copyText(this, getString(R.string.crash_title), report)) {
                    Toast.makeText(this, R.string.crash_copied, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.action_close, null)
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
                    title = {
                        // The name drawn as in the app icon.
                        Wordmark()
                    },
                    actions = {
                        IconButton(onClick = { isSettingsOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = stringResource(R.string.home_settings)
                            )
                        }
                        if (historyItems.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { isMenuOpen = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_more))
                                }
                                DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.home_delete_all)) },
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
            title = { Text(stringResource(R.string.history_disable_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.history_disable_dialog_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.disableHistory(deleteSaved = true)
                        showDisableHistoryDialog = false
                        Toast.makeText(context, R.string.history_saved_deleted, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.history_disable_dialog_delete)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.disableHistory(deleteSaved = false)
                    showDisableHistoryDialog = false
                }) { Text(stringResource(R.string.history_disable_dialog_keep)) }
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
                Text(stringResource(R.string.model_delete_dialog_title, model.name))
            },
            text = {
                Text(stringResource(R.string.model_delete_dialog_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(model.id)
                        modelToDelete = null
                        Toast.makeText(context, R.string.model_deleted, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { modelToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    var isLanguageDialogOpen by remember { mutableStateOf(false) }
    if (isLanguageDialogOpen) {
        SingleChoiceDialog(
            title = stringResource(R.string.settings_language),
            options = TRANSCRIPTION_LANGUAGES,
            selected = transcriptionLanguage,
            onSelect = {
                viewModel.setTranscriptionLanguage(it)
                isLanguageDialogOpen = false
            },
            onDismiss = { isLanguageDialogOpen = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(key = "section_transcription") { SettingsSection(stringResource(R.string.settings_section_transcription)) }
            item(key = "transcription_language") {
                ValueSetting(
                    title = stringResource(R.string.settings_language),
                    value = TRANSCRIPTION_LANGUAGES.firstOrNull { it.first == transcriptionLanguage }?.second
                        ?: transcriptionLanguage,
                    onClick = { isLanguageDialogOpen = true }
                )
            }
            item(key = "cleaner_switch") {
                SwitchSetting(
                    title = stringResource(R.string.settings_cleaner),
                    description = stringResource(R.string.settings_cleaner_description),
                    checked = isCleanerEnabled,
                    onCheckedChange = { viewModel.toggleTextCleaner(it) }
                )
            }

            item(key = "section_privacy") { SettingsSection(stringResource(R.string.settings_section_privacy)) }
            item(key = "history_opt_in_switch") {
                SwitchSetting(
                    title = stringResource(R.string.settings_history),
                    description = stringResource(R.string.settings_history_description),
                    checked = isHistoryOptIn,
                    onCheckedChange = { enabled ->
                        if (!enabled && viewModel.hasSavedHistory()) showDisableHistoryDialog = true
                        else viewModel.toggleHistoryOptIn(enabled)
                    }
                )
            }

            item(key = "section_models") { SettingsSection(stringResource(R.string.settings_section_models)) }
            item(key = "free_memory") {
                Text(
                    text = stringResource(R.string.settings_free_memory, formatMemory(availableRam)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            items(
                items = transcriptionModels,
                key = { it.info.id },
                contentType = { "model_item" }
            ) { modelState ->
                ModelRow(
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

            // Only worth a section when there is more than the built-in rules to choose from.
            if (cleaningModels.isNotEmpty()) {
                item(key = "section_cleaner") { SettingsSection(stringResource(R.string.settings_section_cleaner)) }
                item(key = "rules_cleaner") {
                    val isRulesSelected = selectedCleanerId == "rules"
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_rules_cleaner)) },
                        supportingContent = {
                            Text(stringResource(if (isRulesSelected) R.string.model_in_use else R.string.settings_rules_cleaner_description))
                        },
                        trailingContent = {
                            if (!isRulesSelected) TextButton(onClick = { onSelectCleaner("rules") }) { Text(stringResource(R.string.action_use)) }
                        }
                    )
                }
                items(
                    items = cleaningModels,
                    key = { it.info.id },
                    contentType = { "model_item" }
                ) { modelState ->
                    ModelRow(
                        state = modelState,
                        onDownloadClick = onDownload,
                        onSelectClick = onSelectCleaner,
                        onDeleteClick = onDelete
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    // Read here, where they follow configuration changes, for the callbacks below.
    val deletedText = stringResource(R.string.history_deleted)
    val undoText = stringResource(R.string.action_cancel)
    val copiedText = stringResource(R.string.text_copied)
    val clipLabel = stringResource(R.string.clip_label_transcription)
    val shareTitle = stringResource(R.string.share_transcription)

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
                    message = deletedText,
                    actionLabel = undoText,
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
            title = { Text(stringResource(R.string.history_reset_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.history_reset_dialog_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetUnreadableHistory()
                        showResetHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.history_reset_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetHistoryDialog = false }) { Text(stringResource(R.string.action_cancel)) }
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
                Text(stringResource(R.string.history_clear_dialog_title), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(stringResource(R.string.history_clear_dialog_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearHistory()
                        onClearHistoryDialogClosed()
                        Toast.makeText(context, R.string.history_cleared, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.home_delete_all))
                }
            },
            dismissButton = {
                TextButton(onClick = onClearHistoryDialogClosed) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // An opened transcription: the same sheet as a shared voice message, without the audio.
    selectedDetailItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { selectedDetailItem = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            TranscriptionSheetContent(
                title = historyDate(item.timestampMs, nowMs),
                subtitle = historyDetailSubtitle(item.durationSeconds, item.transcribedText),
                uiState = sheetUiState(TranscriptionState.Success(item.transcribedText)),
                playback = SheetPlayback(),
                // The sheet confirms the copy where Android does not.
                onCopyClick = { text -> copyText(context, clipLabel, text) },
                onShareClick = { text ->
                    val sendIntent = android.content.Intent().apply {
                        action = android.content.Intent.ACTION_SEND
                        putExtra(android.content.Intent.EXTRA_TEXT, text)
                        type = "text/plain"
                    }
                    context.startActivity(android.content.Intent.createChooser(sendIntent, shareTitle))
                },
                onClose = { selectedDetailItem = null },
                onCancelClick = {},
                onChooseModel = {},
                onPlayAudioClick = {},
                onSeekAudio = {},
                onDelete = {
                    selectedDetailItem = null
                    deleteWithUndo(item)
                }
            )
        }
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
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_icon)) },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear))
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
                        text = stringResource(R.string.search_no_results, searchQuery),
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
                            if (copyText(context, clipLabel, text)) {
                                coroutineScope.launch { snackbarHostState.showSnackbar(copiedText) }
                            }
                        },
                        onDeleteClick = { deleteWithUndo(it) }
                    )
                }
            }
        }
    }
}
