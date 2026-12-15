package it.tldl.app.core.database

import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/** The encrypted history store, or why it cannot be used now. */
sealed interface DaoState {
    class Open(val dao: TranscriptionDao) : DaoState
    class Unavailable(val cause: Throwable) : DaoState
    data object KeyLost : DaoState
}

/** Whether the saved history can be read: unavailable is not the same as empty. */
enum class HistoryAvailability { AVAILABLE, UNAVAILABLE, KEY_LOST }

class HistoryRepository(
    private val context: android.content.Context? = null,
    private val daoProvider: () -> DaoState = { DaoState.Unavailable(IllegalStateException("Nessun database")) },
    isOptInEnabled: Boolean = false,
    /** Deletes the encrypted history, its passphrase and its key. */
    private val resetStore: () -> Unit = {},
    /** Whether an encrypted history is saved on disk, even one not opened yet. */
    private val savedStoreExists: () -> Boolean = { false },
) {
    // Opened only on first use: every access goes through persistentDao(), so without opt-in
    // neither SQLCipher nor the KeyStore are touched. Only a successful open is kept.
    @Volatile
    private var openDao: TranscriptionDao? = null

    private val availabilityFlow = kotlinx.coroutines.flow.MutableStateFlow(HistoryAvailability.AVAILABLE)
    val availability: kotlinx.coroutines.flow.StateFlow<HistoryAvailability> = availabilityFlow.asStateFlow()

    private fun persistentDao(): TranscriptionDao? {
        if (!isOptInEnabled) return null
        openDao?.let { return it }
        return synchronized(this) {
            openDao ?: when (val state = daoProvider()) {
                is DaoState.Open -> {
                    availabilityFlow.value = HistoryAvailability.AVAILABLE
                    state.dao.also { openDao = it }
                }
                is DaoState.Unavailable -> {
                    android.util.Log.w("HistoryRepository", "Encrypted history unavailable", state.cause)
                    availabilityFlow.value = HistoryAvailability.UNAVAILABLE
                    null
                }
                DaoState.KeyLost -> {
                    availabilityFlow.value = HistoryAvailability.KEY_LOST
                    null
                }
            }
        }
    }

    /** Whether turning the history off leaves saved transcriptions behind on disk. */
    fun hasSavedHistory(): Boolean = savedStoreExists()

    /**
     * Turns the persistent history off. With [deleteSaved] the transcriptions already saved
     * are deleted for good, with the database file and its key; otherwise they stay on disk,
     * encrypted and hidden, and come back when the history is turned on again.
     */
    fun disablePersistentHistory(deleteSaved: Boolean) {
        isOptInEnabled = false
        if (deleteSaved) resetPersistentHistory()
    }

    /**
     * Deletes the saved history for good, with its key: the way out when the key is lost.
     * The next save creates a new encrypted database.
     */
    fun resetPersistentHistory() {
        synchronized(this) {
            openDao = null
            resetStore()
            availabilityFlow.value = HistoryAvailability.AVAILABLE
        }
    }

    // RAM Session Store (Default behavior)
    private val sessionMemoryStore = java.util.Collections.synchronizedList(mutableListOf<TranscriptionEntity>())
    private val nextSessionId = AtomicLong(-1L)

    private var _isOptInEnabledState: Boolean = isOptInEnabled

    var isOptInEnabled: Boolean
        get() {
            context?.let { ctx ->
                val prefs = ctx.getSharedPreferences("tldl_prefs", android.content.Context.MODE_PRIVATE)
                return prefs.getBoolean("enable_history_opt_in", false)
            }
            return _isOptInEnabledState
        }
        set(value) {
            _isOptInEnabledState = value
            context?.let { ctx ->
                val prefs = ctx.getSharedPreferences("tldl_prefs", android.content.Context.MODE_PRIVATE)
                prefs.edit().putBoolean("enable_history_opt_in", value).apply()
            }
        }

    private val sessionFlow = kotlinx.coroutines.flow.MutableStateFlow<List<TranscriptionEntity>>(emptyList())

    fun getHistoryFlow(): kotlinx.coroutines.flow.Flow<List<TranscriptionEntity>> {
        return persistentDao()?.getAllFlow() ?: sessionFlow.asStateFlow()
    }

    suspend fun saveTranscription(fileName: String, text: String, durationSeconds: Int = 0) {
        val persistentEntity = TranscriptionEntity(
            fileName = fileName,
            transcribedText = text,
            durationSeconds = durationSeconds
        )
        val sessionEntity = persistentEntity.copy(id = nextSessionId.getAndDecrement())

        // Salva sempre in RAM per la sessione corrente
        synchronized(sessionMemoryStore) {
            sessionMemoryStore.add(0, sessionEntity)
            sessionFlow.value = sessionMemoryStore.toList()
        }

        // Salva nel database cifrato solo se l'utente ha attivato l'opt-in nelle impostazioni
        persistentDao()?.insert(persistentEntity)
    }

    suspend fun getRecentTranscriptions(): List<TranscriptionEntity> {
        return persistentDao()?.getAll() ?: synchronized(sessionMemoryStore) {
            sessionMemoryStore.toList()
        }
    }

    suspend fun deleteTranscription(id: Long) {
        synchronized(sessionMemoryStore) {
            sessionMemoryStore.removeAll { it.id == id }
            sessionFlow.value = sessionMemoryStore.toList()
        }
        persistentDao()?.deleteById(id)
    }

    suspend fun clearAllTranscriptions() {
        synchronized(sessionMemoryStore) {
            sessionMemoryStore.clear()
            sessionFlow.value = emptyList()
        }
        persistentDao()?.clearAll()
    }

    fun clearSessionMemory() {
        synchronized(sessionMemoryStore) {
            sessionMemoryStore.clear()
            sessionFlow.value = emptyList()
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: HistoryRepository? = null

        fun getInstance(context: android.content.Context): HistoryRepository {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                val prefs = appContext.getSharedPreferences("tldl_prefs", android.content.Context.MODE_PRIVATE)
                val isOptIn = prefs.getBoolean("enable_history_opt_in", false)
                val daoProvider = {
                    when (val state = DatabaseProvider.open(appContext)) {
                        is DatabaseState.Open -> DaoState.Open(state.database.transcriptionDao())
                        is DatabaseState.Unavailable -> DaoState.Unavailable(state.cause)
                        DatabaseState.KeyLost -> DaoState.KeyLost
                    }
                }
                val instance = HistoryRepository(
                    context = appContext,
                    daoProvider = daoProvider,
                    isOptInEnabled = isOptIn,
                    resetStore = { DatabaseProvider.reset(appContext) },
                    savedStoreExists = { DatabaseProvider.databaseFiles(appContext).any { it.exists() } },
                )
                INSTANCE = instance
                instance
            }
        }
    }
}
