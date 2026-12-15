package it.tldl.app.core.database

import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

class HistoryRepository(
    private val context: android.content.Context? = null,
    daoProvider: () -> TranscriptionDao? = { null },
    isOptInEnabled: Boolean = false
) {
    // Opened only on first use: every access goes through persistentDao(), so without opt-in
    // neither SQLCipher nor the KeyStore are touched.
    private val dao: TranscriptionDao? by lazy(daoProvider)

    private fun persistentDao(): TranscriptionDao? = if (isOptInEnabled) dao else null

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
                    try {
                        DatabaseProvider.getDatabase(appContext).transcriptionDao()
                    } catch (t: Throwable) {
                        android.util.Log.e("HistoryRepository", "Failed to open encrypted database", t)
                        null
                    }
                }
                val instance = HistoryRepository(context = appContext, daoProvider = daoProvider, isOptInEnabled = isOptIn)
                INSTANCE = instance
                instance
            }
        }
    }
}
