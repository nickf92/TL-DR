package it.tldl.app.core.stt

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.*
import java.io.File

/** Silero VAD model bundled in the app's assets. */
private const val VAD_MODEL_ASSET = "silero_vad.onnx"

/** Samples the VAD reads at a time (the window Silero expects at 16 kHz). */
private const val VAD_WINDOW_SAMPLES = 512

/** Inference threads: one per core, up to 4, past which phones gain little. */
internal fun recommendedThreadCount(cores: Int = Runtime.getRuntime().availableProcessors()): Int =
    cores.coerceIn(1, 4)

/**
 * With [assetManager], the offline models decode only the speech that the Silero VAD finds;
 * without it, the audio is cut into fixed windows.
 */
class SherpaOnnxEngine(private val assetManager: AssetManager? = null) : SpeechToTextEngine {

    private var onlineRecognizer: OnlineRecognizer? = null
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

        if (type == ModelType.ZIPFORMER) {
            // Zipformer (Online)
            require(encoder != null && decoder != null && joiner != null && tokens != null) {
                "File del modello Zipformer incompleti in: ${modelDirectory.absolutePath}"
            }
            val config = OnlineRecognizerConfig(
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        joiner = joiner.absolutePath,
                    ),
                    tokens = tokens.absolutePath,
                    numThreads = recommendedThreadCount(),
                    debug = false
                ),
                decodingMethod = "greedy_search",
                maxActivePaths = 4
            )
            onlineRecognizer = OnlineRecognizer(null, config)
        } else if (type == ModelType.PARAKEET) {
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

    /** The speech segments of [samples], in order, without the silence between them. */
    private fun detectSpeech(vad: Vad, samples: FloatArray): List<FloatArray> {
        val segments = mutableListOf<FloatArray>()
        fun drain() {
            while (!vad.empty()) {
                segments += vad.front().samples
                vad.pop()
            }
        }
        vad.reset()
        for (start in samples.indices step VAD_WINDOW_SAMPLES) {
            vad.acceptWaveform(samples.copyOfRange(start, minOf(start + VAD_WINDOW_SAMPLES, samples.size)))
            drain()
        }
        vad.flush()
        drain()
        return segments
    }

    override fun transcribeStream(
        samples: ShortArray,
        onProgress: (progressPercent: Int, partialText: String) -> Unit
    ): String {
        return if (onlineRecognizer != null) {
            transcribeOnline(samples, onProgress)
        } else if (offlineRecognizer != null) {
            transcribeOffline(samples, onProgress)
        } else {
            "Errore: Motore non inizializzato"
        }
    }

    private fun transcribeOnline(
        samples: ShortArray,
        onProgress: (progressPercent: Int, partialText: String) -> Unit
    ): String {
        val engine = onlineRecognizer!!
        val stream = engine.createStream()
        return try {
            val floatSamples = FloatArray(samples.size) { samples[it] / 32768.0f }
            val chunkSize = 16000
            val totalChunks = (floatSamples.size + chunkSize - 1) / chunkSize
            var fullResult = ""
            
            for (i in 0 until totalChunks) {
                val start = i * chunkSize
                val end = minOf(start + chunkSize, floatSamples.size)
                stream.acceptWaveform(floatSamples.copyOfRange(start, end), 16000)
                while (engine.isReady(stream)) {
                    engine.decode(stream)
                }
                val text = engine.getResult(stream).text
                if (text.isNotEmpty()) {
                    fullResult = text
                    // Same 20-95% range as the offline path: the pipeline already reported 20%.
                    onProgress(20 + ((i + 1) * 75 / totalChunks), fullResult)
                }
            }
            fullResult
        } finally {
            stream.release()
        }
    }

    private fun transcribeOffline(
        samples: ShortArray,
        onProgress: (progressPercent: Int, partialText: String) -> Unit
    ): String {
        val engine = offlineRecognizer!!
        val floatSamples = FloatArray(samples.size) { samples[it] / 32768.0f }

        // Whisper operates on 30-second windows, and shorter chunks keep Parakeet's memory low.
        // With the VAD, only speech is decoded, so silence cannot make Whisper hallucinate
        // and no word is cut at a chunk edge.
        val chunks = vad?.let { SpeechChunker.group(detectSpeech(it, floatSamples)) }
            ?: SpeechChunker.split(floatSamples)

        val fullTextBuilder = StringBuilder()
        chunks.forEachIndexed { i, chunk ->
            val stream = engine.createStream()
            try {
                stream.acceptWaveform(chunk, SpeechChunker.SAMPLE_RATE)
                engine.decode(stream)
                val text = engine.getResult(stream).text.trim()

                if (text.isNotEmpty()) {
                    if (fullTextBuilder.isNotEmpty()) fullTextBuilder.append(" ")
                    fullTextBuilder.append(text)
                }
            } finally {
                stream.release()
            }

            val progress = (20 + (((i + 1) * 75) / chunks.size)).coerceIn(20, 95)
            onProgress(progress, fullTextBuilder.toString())
        }

        return fullTextBuilder.toString()
    }

    override fun release() {
        onlineRecognizer?.release()
        onlineRecognizer = null
        offlineRecognizer?.release()
        offlineRecognizer = null
        vad?.release()
        vad = null
        loaded = null
    }
}
