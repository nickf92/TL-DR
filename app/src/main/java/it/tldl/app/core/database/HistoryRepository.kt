package it.tldl.app.core.database

import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

class HistoryRepository(
    private val context: android.content.Context? = null,
    private val dao: TranscriptionDao? = null,
    isOptInEnabled: Boolean = false
) {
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
        return if (isOptInEnabled && dao != null) {
            dao.getAllFlow()
        } else {
            sessionFlow.asStateFlow()
        }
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
        if (isOptInEnabled && dao != null) {
            dao.insert(persistentEntity)
        }
    }

    suspend fun getRecentTranscriptions(): List<TranscriptionEntity> {
        return if (isOptInEnabled && dao != null) {
            dao.getAll()
        } else {
            synchronized(sessionMemoryStore) {
                sessionMemoryStore.toList()
            }
        }
    }

    suspend fun deleteTranscription(id: Long) {
        synchronized(sessionMemoryStore) {
            sessionMemoryStore.removeAll { it.id == id }
            sessionFlow.value = sessionMemoryStore.toList()
        }
        if (isOptInEnabled && dao != null) {
            dao.deleteById(id)
        }
    }

    suspend fun clearAllTranscriptions() {
        synchronized(sessionMemoryStore) {
            sessionMemoryStore.clear()
            sessionFlow.value = emptyList()
        }
        if (isOptInEnabled && dao != null) {
            dao.clearAll()
        }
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
                val db = try {
                    DatabaseProvider.getDatabase(appContext)
                } catch (t: Throwable) {
                    android.util.Log.e("HistoryRepository", "Failed to open encrypted database", t)
                    null
                }
                val instance = HistoryRepository(context = appContext, dao = db?.transcriptionDao(), isOptInEnabled = isOptIn)
                INSTANCE = instance
                instance
            }
        }
    }
}
