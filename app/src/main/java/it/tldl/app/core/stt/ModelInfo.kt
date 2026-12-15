package it.tldl.app.core.stt

import androidx.compose.runtime.Immutable

enum class ModelType {
    WHISPER,
    PARAKEET
}

enum class ModelCategory {
    TRANSCRIPTION,
    TEXT_CLEANING
}

@Immutable
data class ModelInfo(
    val id: String,
    val name: String,
    val ramRequiredMb: Long,
    val sizeMb: Long = 100,
    val engine: String = "sherpa-onnx",
    val type: ModelType = ModelType.WHISPER,
    val category: ModelCategory = ModelCategory.TRANSCRIPTION,
    val downloadUrl: String = "",
    val isIdealCap: Boolean = false,
    val requiredFiles: List<String> = listOf("encoder.onnx", "decoder.onnx", "tokens.txt"),
    /** One line on what the model is good at, shown under its name. */
    val description: String = "",
)
