package it.tldl.app.core.stt

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

/** Silero VAD model bundled in the app's assets. */
private const val VAD_MODEL_ASSET = "silero_vad.onnx"

/** Samples the VAD reads at a time (the window Silero expects at 16 kHz). */
private const val VAD_WINDOW_SAMPLES = 512

/** Audio read between two progress reports when no chunk was decoded: 10 s. */
private const val PROGRESS_EVERY_SAMPLES = 10L * SpeechChunker.SAMPLE_RATE

/** Inference threads: one per core, up to 4, past which phones gain little. */
internal fun recommendedThreadCount(cores: Int = Runtime.getRuntime().availableProcessors()): Int =
    cores.coerceIn(1, 4)

/**
 * With [assetManager], the offline models decode only the speech that the Silero VAD finds;
 * without it, the audio is cut into fixed windows.
 */
class SherpaOnnxEngine(private val assetManager: AssetManager? = null) : SpeechToTextEngine {

    private var offlineRecognizer: OfflineRecognizer? = null
    private var vad: Vad? = null

    /** What the recognizer in memory was built from, to reuse it for the next audio. */
    private var loaded: Triple<File, String, ModelType>? = null

    override fun initialize(modelDirectory: File, language: String, type: ModelType) {
        val requested = Triple(modelDirectory, language, type)
        if (requested == loaded) return
        release()
        val files = modelDirectory.listFiles() ?: emptyArray()
        
        val encoder = files.find { it.name.contains("encoder") && it.name.endsWith(".onnx") }
        val decoder = files.find { it.name.contains("decoder") && it.name.endsWith(".onnx") }
        val joiner = files.find { it.name.contains("joiner") && it.name.endsWith(".onnx") }
        val tokens = files.find { it.name.contains("tokens") && it.name.endsWith(".txt") }

        if (type == ModelType.PARAKEET) {
            // NeMo Parakeet TDT (Offline): detects the language by itself, with punctuation and capitals.
            require(encoder != null && decoder != null && joiner != null && tokens != null) {
                "File del modello Parakeet incompleti in: ${modelDirectory.absolutePath}"
            }
            val config = OfflineRecognizerConfig(
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        joiner = joiner.absolutePath,
                    ),
                    tokens = tokens.absolutePath,
                    modelType = "nemo_transducer",
                    numThreads = recommendedThreadCount(),
                    debug = false
                ),
                decodingMethod = "greedy_search"
            )
            offlineRecognizer = OfflineRecognizer(null, config)
            vad = assetManager?.let { createVad(it) }
        } else {
            // Whisper (Offline)
            require(encoder != null && decoder != null && tokens != null) {
                "File del modello Whisper incompleti in: ${modelDirectory.absolutePath}"
            }
            val config = OfflineRecognizerConfig(
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        language = language,
                        task = "transcribe"
                    ),
                    tokens = tokens.absolutePath,
                    numThreads = recommendedThreadCount(),
                    debug = false
                ),
                decodingMethod = "greedy_search"
            )
            offlineRecognizer = OfflineRecognizer(null, config)
            vad = assetManager?.let { createVad(it) }
        }
        loaded = requested
    }

    private fun createVad(assets: AssetManager) = Vad(
        assetManager = assets,
        config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = VAD_MODEL_ASSET,
                threshold = 0.5F,
                minSilenceDuration = 0.5F,
                minSpeechDuration = 0.25F,
                windowSize = VAD_WINDOW_SAMPLES,
                maxSpeechDuration = 20.0F,
            ),
            sampleRate = SpeechChunker.SAMPLE_RATE,
            numThreads = 1,
        )
    )

    override suspend fun transcribe(
        audio: ReceiveChannel<ShortArray>,
        onProgress: (samplesRead: Long, partialText: String) -> Unit
    ): String {
        val engine = offlineRecognizer ?: return "Errore: Motore non inizializzato"
        val vad = vad

        // Whisper operates on 30-second windows, and shorter chunks keep Parakeet's memory low.
        // With the VAD, only speech is decoded, so silence cannot make Whisper hallucinate
        // and no word is cut at a chunk edge; without it, the audio is cut into plain windows.
        val chunker = if (vad != null) StreamingChunker() else StreamingChunker(gapSamples = 0)
        val windows = Windower(VAD_WINDOW_SAMPLES)
        val text = StringBuilder()
        var samplesRead = 0L
        var reportedAt = 0L

        fun decode(chunk: FloatArray) {
            val stream = engine.createStream()
            try {
                stream.acceptWaveform(chunk, SpeechChunker.SAMPLE_RATE)
                engine.decode(stream)
                val chunkText = engine.getResult(stream).text.trim()
                if (chunkText.isNotEmpty()) {
                    if (text.isNotEmpty()) text.append(" ")
                    text.append(chunkText)
                }
            } finally {
                stream.release()
            }
            reportedAt = samplesRead
            onProgress(samplesRead, text.toString())
        }

        /** Hands the speech the VAD has finished to the chunker. */
        fun drainSpeech(vad: Vad) {
            while (!vad.empty()) {
                chunker.add(vad.front().samples).forEach(::decode)
                vad.pop()
            }
        }

        vad?.reset()
        for (block in audio) {
            samplesRead += block.size
            val samples = FloatArray(block.size) { block[it] / 32768.0f }
            if (vad != null) {
                for (window in windows.push(samples)) {
                    vad.acceptWaveform(window)
                    drainSpeech(vad)
                }
            } else {
                chunker.add(samples).forEach(::decode)
            }
            // Long silences decode nothing: still say how far the reading is.
            if (samplesRead - reportedAt >= PROGRESS_EVERY_SAMPLES) {
                reportedAt = samplesRead
                onProgress(samplesRead, text.toString())
            }
            currentCoroutineContext().ensureActive()
        }
        if (vad != null) {
            windows.rest()?.let { vad.acceptWaveform(it) }
            vad.flush()
            drainSpeech(vad)
        }
        chunker.flush()?.let(::decode)

        return text.toString()
    }

    override fun release() {
        offlineRecognizer?.release()
        offlineRecognizer = null
        vad?.release()
        vad = null
        loaded = null
    }
}
