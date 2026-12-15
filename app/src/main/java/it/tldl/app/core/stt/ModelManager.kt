package it.tldl.app.core.stt

import android.content.Context
import java.io.File

class ModelManager(private val context: Context) {

    private val modelsDir = File(context.filesDir, "models")
    private val prefs = context.getSharedPreferences("tldl_prefs", Context.MODE_PRIVATE)

    init {
        if (!modelsDir.exists()) modelsDir.mkdirs()
        // Free the space taken by text-cleaning models that are no longer offered.
        RETIRED_MODEL_IDS.forEach { File(modelsDir, it).deleteRecursively() }
    }

    private companion object {
        val RETIRED_MODEL_IDS = listOf("punct-onnx", "smollm-onnx")
    }

    fun getAvailableModels(): List<ModelInfo> {
        return listOf(
            // --- TRASCRIZIONE AUDIO ---
            ModelInfo(
                id = "whisper-base",
                name = "Whisper Base",
                description = "Multilingua, veloce",
                ramRequiredMb = 600,
                sizeMb = 150,
                category = ModelCategory.TRANSCRIPTION,
                type = ModelType.WHISPER,
                isIdealCap = true,
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/",
                requiredFiles = listOf("base-encoder.int8.onnx", "base-decoder.int8.onnx", "base-tokens.txt")
            ),
            ModelInfo(
                id = "whisper-small",
                name = "Whisper Small",
                description = "Multilingua, più precisa",
                ramRequiredMb = 1200,
                sizeMb = 375,
                category = ModelCategory.TRANSCRIPTION,
                type = ModelType.WHISPER,
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/",
                requiredFiles = listOf("small-encoder.int8.onnx", "small-decoder.int8.onnx", "small-tokens.txt")
            ),
            ModelInfo(
                id = "parakeet-tdt-v3",
                name = "Parakeet TDT v3",
                description = "25 lingue europee, la più precisa",
                ramRequiredMb = 1500,
                sizeMb = 671,
                category = ModelCategory.TRANSCRIPTION,
                type = ModelType.PARAKEET,
                downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/",
                requiredFiles = listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt")
            )
        )
    }

    fun isModelDownloaded(modelId: String): Boolean {
        val modelFolder = File(modelsDir, modelId)
        val info = getAvailableModels().find { it.id == modelId } ?: return false
        return info.requiredFiles.all { File(modelFolder, it).exists() }
    }

    fun getModelPath(modelId: String): File? {
        val modelFolder = File(modelsDir, modelId)
        return if (isModelDownloaded(modelId)) modelFolder else null
    }

    fun isTextCleanerEnabled(): Boolean {
        return prefs.getBoolean("enable_text_cleaner", false)
    }

    fun setTextCleanerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("enable_text_cleaner", enabled).apply()
    }

    /** Whisper language code; an empty string lets Whisper detect the language. */
    fun getTranscriptionLanguage(): String {
        return prefs.getString("transcription_language", DEFAULT_TRANSCRIPTION_LANGUAGE) ?: DEFAULT_TRANSCRIPTION_LANGUAGE
    }

    fun setTranscriptionLanguage(language: String) {
        prefs.edit().putString("transcription_language", language).apply()
    }

    fun getSelectedModelId(): String? {
        return prefs.getString("selected_model_id", null)
    }

    fun setSelectedModel(modelId: String) {
        prefs.edit().putString("selected_model_id", modelId).apply()
    }

    fun getSelectedTextCleanerId(): String {
        val id = prefs.getString("selected_text_cleaner_id", "rules") ?: "rules"
        // Cleaners that were removed from the catalog fall back to the rule-based engine.
        return if (getAvailableModels().any { it.id == id }) id else "rules"
    }

    fun setSelectedTextCleanerId(cleanerId: String) {
        prefs.edit().putString("selected_text_cleaner_id", cleanerId).apply()
    }

    fun deleteModel(modelId: String): Boolean {
        val modelFolder = File(modelsDir, modelId)
        val success = if (modelFolder.exists()) modelFolder.deleteRecursively() else false
        if (getSelectedModelId() == modelId) {
            prefs.edit().remove("selected_model_id").apply()
        }
        if (getSelectedTextCleanerId() == modelId) {
            prefs.edit().putString("selected_text_cleaner_id", "rules").apply()
        }
        return success
    }

    fun getActiveModel(): ModelInfo? {
        val selectedId = getSelectedModelId()
        if (selectedId != null && isModelDownloaded(selectedId)) {
            getAvailableModels().find { it.id == selectedId }?.let { return it }
        }

        val downloaded = getAvailableModels()
            .filter { it.category == ModelCategory.TRANSCRIPTION }
            .filter { isModelDownloaded(it.id) }
            
        if (downloaded.isEmpty()) return null

        val freeRam = RamCalculator.getAvailableRamMb(context)
        return RamCalculator.selectSmartDefaultModel(downloaded, freeRam) ?: downloaded.first()
    }
}

const val DEFAULT_TRANSCRIPTION_LANGUAGE = "it"

/** Languages offered in the settings: Whisper code to display name. */
val TRANSCRIPTION_LANGUAGES = listOf(
    "" to "Rilevamento automatico",
    "it" to "Italiano",
    "en" to "Inglese",
    "es" to "Spagnolo",
    "fr" to "Francese",
    "de" to "Tedesco"
)
