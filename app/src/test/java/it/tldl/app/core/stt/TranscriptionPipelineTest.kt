package it.tldl.app.core.stt

import it.tldl.app.core.audio.AudioProcessor
import it.tldl.app.core.service.MissingModelException
import it.tldl.app.core.service.TranscriptionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

class FakeAudioProcessor : AudioProcessor() {
    var decodeCalled = false
    override suspend fun decode(file: File, onTotalSamples: (Long) -> Unit, sink: suspend (ShortArray) -> Unit) {
        decodeCalled = true
        onTotalSamples(16000)
        sink(ShortArray(16000) { 0 })
    }
}

class FakeSpeechToTextEngine(private val result: String = "Ciao mondo") : SpeechToTextEngine {
    var initializedWithDir: File? = null
    var initializedWithLanguage: String? = null
    var initializedWithType: ModelType? = null
    var isReleased = false

    override fun initialize(modelDirectory: File, language: String, type: ModelType) {
        initializedWithDir = modelDirectory
        initializedWithLanguage = language
        initializedWithType = type
    }

    override suspend fun transcribe(
        audio: ReceiveChannel<ShortArray>,
        onProgress: (samplesRead: Long, partialText: String) -> Unit
    ): String {
        var read = 0L
        for (block in audio) read += block.size
        onProgress(read, result)
        return result
    }

    override fun release() {
        isReleased = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TranscriptionPipelineTest {

    private lateinit var modelManager: ModelManager
    private lateinit var testAudioFile: File

    @Before
    fun setUp() {
        modelManager = ModelManager(RuntimeEnvironment.getApplication())
        testAudioFile = File.createTempFile("test_audio", ".wav")
    }

    @Test
    fun `execute returns error when no active model is downloaded`() = runTest {
        val fakeAudioProcessor = FakeAudioProcessor()
        val fakeSttEngine = FakeSpeechToTextEngine()

        val pipeline = TranscriptionPipeline(
            audioProcessor = fakeAudioProcessor,
            sttEngine = fakeSttEngine,
            modelManager = modelManager
        )

        var caughtException: Exception? = null
        try {
            pipeline.execute(testAudioFile) {}
        } catch (e: Exception) {
            caughtException = e
        }

        assertTrue(caughtException is MissingModelException)
        assertTrue(fakeSttEngine.isReleased)
    }

    @Test
    fun `a chosen model whose files are missing is a missing model too`() = runTest {
        modelManager.setSelectedModel("whisper-small")

        var caughtException: Exception? = null
        try {
            TranscriptionPipeline(
                audioProcessor = FakeAudioProcessor(),
                sttEngine = FakeSpeechToTextEngine(),
                modelManager = modelManager
            ).execute(testAudioFile) {}
        } catch (e: Exception) {
            caughtException = e
        }

        assertTrue(caughtException is MissingModelException)
    }

    @Test
    fun `progress carries only transcribed speech, never status messages`() = runTest {
        installWhisperBase()
        modelManager.setTextCleanerEnabled(true)
        val states = mutableListOf<TranscriptionState>()

        TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = FakeSpeechToTextEngine("ehm ciao"),
            modelManager = modelManager
        ).execute(testAudioFile) { states += it }

        val texts = states.filterIsInstance<TranscriptionState.Transcribing>().map { it.partialText }
        assertTrue(texts.all { it.isEmpty() || it == "ehm ciao" })
        assertEquals("ehm ciao", texts.last())
    }

    private fun installWhisperBase() = installModel("whisper-base")

    private fun installModel(id: String) {
        val model = modelManager.getAvailableModels().first { it.id == id }
        val dir = File(RuntimeEnvironment.getApplication().filesDir, "models/${model.id}")
        dir.mkdirs()
        model.requiredFiles.forEach { File(dir, it).writeText("fake") }
    }

    @Test
    fun `execute passes the configured language to the engine`() = runTest {
        installWhisperBase()
        modelManager.setTranscriptionLanguage("en")
        val fakeSttEngine = FakeSpeechToTextEngine()

        TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = fakeSttEngine,
            modelManager = modelManager
        ).execute(testAudioFile) {}

        assertEquals("en", fakeSttEngine.initializedWithLanguage)
    }

    @Test
    fun `language defaults to Italian`() {
        assertEquals("it", modelManager.getTranscriptionLanguage())
    }

    @Test
    fun `text cleaner runs only for Italian`() = runTest {
        installWhisperBase()
        modelManager.setTextCleanerEnabled(true)

        modelManager.setTranscriptionLanguage("en")
        val english = TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = FakeSpeechToTextEngine("ehm hello"),
            modelManager = modelManager
        ).execute(File.createTempFile("test_audio", ".wav")) {}

        modelManager.setTranscriptionLanguage("it")
        val italian = TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = FakeSpeechToTextEngine("ehm ciao"),
            modelManager = modelManager
        ).execute(File.createTempFile("test_audio", ".wav")) {}

        assertEquals("ehm hello", english)
        assertEquals("Ciao", italian)
    }

    @Test
    fun `execute passes the Parakeet model type to the engine`() = runTest {
        installModel("parakeet-tdt-v3")
        modelManager.setSelectedModel("parakeet-tdt-v3")
        val fakeSttEngine = FakeSpeechToTextEngine()

        TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = fakeSttEngine,
            modelManager = modelManager
        ).execute(testAudioFile) {}

        assertEquals(ModelType.PARAKEET, fakeSttEngine.initializedWithType)
        assertEquals(
            File(RuntimeEnvironment.getApplication().filesDir, "models/parakeet-tdt-v3"),
            fakeSttEngine.initializedWithDir
        )
    }

    @Test
    fun `Parakeet needs the transducer files of the sherpa-onnx release`() {
        val parakeet = modelManager.getAvailableModels().first { it.id == "parakeet-tdt-v3" }

        assertEquals(ModelType.PARAKEET, parakeet.type)
        assertEquals(
            listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt"),
            parakeet.requiredFiles
        )
        assertTrue(parakeet.downloadUrl.endsWith("/resolve/main/"))
    }

    @Test
    fun `engine stays loaded when the caller keeps it for the next audio`() = runTest {
        installWhisperBase()
        val fakeSttEngine = FakeSpeechToTextEngine()

        TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = fakeSttEngine,
            modelManager = modelManager,
            releaseEngineAfterUse = false
        ).execute(testAudioFile) {}

        assertFalse(fakeSttEngine.isReleased)
    }

    @Test
    fun `engine is released after use by default`() = runTest {
        installWhisperBase()
        val fakeSttEngine = FakeSpeechToTextEngine()

        TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = fakeSttEngine,
            modelManager = modelManager
        ).execute(testAudioFile) {}

        assertTrue(fakeSttEngine.isReleased)
    }

    @Test
    fun `execute deletes the audio by default`() = runTest {
        installWhisperBase()

        TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = FakeSpeechToTextEngine(),
            modelManager = modelManager
        ).execute(testAudioFile) {}

        assertFalse(testAudioFile.exists())
    }

    @Test
    fun `execute leaves the audio to its owner for playback`() = runTest {
        installWhisperBase()

        TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = FakeSpeechToTextEngine(),
            modelManager = modelManager,
            deleteInputAfterUse = false
        ).execute(testAudioFile) {}

        assertTrue(testAudioFile.exists())
    }

    @Test
    fun `execute keeps the audio for its owner also when the transcription fails`() = runTest {
        // No model installed: the pipeline throws.
        try {
            TranscriptionPipeline(
                audioProcessor = FakeAudioProcessor(),
                sttEngine = FakeSpeechToTextEngine(),
                modelManager = modelManager,
                deleteInputAfterUse = false
            ).execute(testAudioFile) {}
        } catch (e: IllegalStateException) {
            // expected
        }

        assertTrue(testAudioFile.exists())
    }

    @Test
    fun `a cancel stops the engine between chunks, with no result and no history`() = runTest {
        installWhisperBase()
        val history = io.mockk.mockk<it.tldl.app.core.database.HistoryRepository>(relaxed = true)
        lateinit var job: kotlinx.coroutines.Job
        var chunksDone = 0
        val engine = object : SpeechToTextEngine {
            override fun initialize(modelDirectory: File, language: String, type: ModelType) {}
            override fun release() {}
            override suspend fun transcribe(
                audio: ReceiveChannel<ShortArray>,
                onProgress: (samplesRead: Long, partialText: String) -> Unit
            ): String {
                for (block in audio) Unit
                for (i in 0 until 5) {
                    chunksDone++
                    if (i == 1) job.cancel() // the user cancels during the second chunk
                    onProgress(3200L * i, "pezzo $i")
                }
                return "tutto"
            }
        }
        val states = mutableListOf<TranscriptionState>()
        val pipeline = TranscriptionPipeline(
            audioProcessor = FakeAudioProcessor(),
            sttEngine = engine,
            modelManager = modelManager,
            historyRepository = history
        )

        job = launch { pipeline.execute(testAudioFile) { states += it } }
        job.join()

        assertTrue(job.isCancelled)
        assertEquals(2, chunksDone)
        assertTrue(states.none { state -> state is TranscriptionState.Success })
        io.mockk.coVerify(exactly = 0) { history.saveTranscription(any(), any(), any()) }
    }

    @Test
    fun `a long file streams through the engine with a bounded buffer`() = runTest {
        installWhisperBase()
        // Two hours of 16 kHz audio in blocks of 4096 samples: about 230 MB if held whole.
        val blockCount = 2 * 3600 * 16000 / 4096
        var sent = 0
        var maxWaiting = 0
        var received = 0L
        val decoder = object : AudioProcessor() {
            override suspend fun decode(file: File, onTotalSamples: (Long) -> Unit, sink: suspend (ShortArray) -> Unit) {
                onTotalSamples(blockCount * 4096L)
                repeat(blockCount) {
                    sink(ShortArray(4096))
                    sent++
                }
            }
        }
        val progress = mutableListOf<Int>()
        val engine = object : SpeechToTextEngine {
            override fun initialize(modelDirectory: File, language: String, type: ModelType) {}
            override fun release() {}
            override suspend fun transcribe(
                audio: ReceiveChannel<ShortArray>,
                onProgress: (samplesRead: Long, partialText: String) -> Unit
            ): String {
                var blocks = 0
                for (block in audio) {
                    blocks++
                    received += block.size
                    maxWaiting = maxOf(maxWaiting, sent - blocks)
                    if (blocks % 1000 == 0) onProgress(received, "testo")
                }
                return "fine"
            }
        }

        val result = TranscriptionPipeline(
            audioProcessor = decoder,
            sttEngine = engine,
            modelManager = modelManager
        ).execute(testAudioFile) { state ->
            if (state is TranscriptionState.Transcribing) progress += state.progress
        }

        assertEquals("fine", result)
        assertEquals(blockCount * 4096L, received)
        assertTrue("blocks waiting: $maxWaiting", maxWaiting <= PCM_BUFFER_BLOCKS + 1)
        assertEquals(progress.sorted(), progress)
        assertTrue(progress.last() in 90..95)
    }

    @Test
    fun `a decoder error stops the transcription with that error`() = runTest {
        installWhisperBase()
        val decoder = object : AudioProcessor() {
            override suspend fun decode(file: File, onTotalSamples: (Long) -> Unit, sink: suspend (ShortArray) -> Unit) {
                sink(ShortArray(4096))
                throw IllegalStateException("file rovinato")
            }
        }
        val states = mutableListOf<TranscriptionState>()

        val error = runCatching {
            TranscriptionPipeline(
                audioProcessor = decoder,
                sttEngine = FakeSpeechToTextEngine(),
                modelManager = modelManager
            ).execute(testAudioFile) { states += it }
        }.exceptionOrNull()

        assertEquals("file rovinato", error?.message)
        assertTrue(states.none { it is TranscriptionState.Success })
    }

    @Test
    fun `an engine that stops reading early does not leave the decoder waiting`() = runTest {
        installWhisperBase()
        val decoder = object : AudioProcessor() {
            override suspend fun decode(file: File, onTotalSamples: (Long) -> Unit, sink: suspend (ShortArray) -> Unit) {
                repeat(1000) { sink(ShortArray(4096)) }
            }
        }
        val engine = object : SpeechToTextEngine {
            override fun initialize(modelDirectory: File, language: String, type: ModelType) {}
            override fun release() {}
            override suspend fun transcribe(
                audio: ReceiveChannel<ShortArray>,
                onProgress: (samplesRead: Long, partialText: String) -> Unit
            ): String = "Errore: Motore non inizializzato"
        }

        val result = TranscriptionPipeline(
            audioProcessor = decoder,
            sttEngine = engine,
            modelManager = modelManager
        ).execute(testAudioFile) {}

        assertEquals("Errore: Motore non inizializzato", result)
    }

    @Test
    fun `the history gets the real length of the audio`() = runTest {
        installWhisperBase()
        val history = io.mockk.mockk<it.tldl.app.core.database.HistoryRepository>(relaxed = true)
        val decoder = object : AudioProcessor() {
            override suspend fun decode(file: File, onTotalSamples: (Long) -> Unit, sink: suspend (ShortArray) -> Unit) {
                // 95 s of audio, though the file declared 100 s.
                onTotalSamples(100L * 16000)
                repeat(95) { sink(ShortArray(16000)) }
            }
        }

        TranscriptionPipeline(
            audioProcessor = decoder,
            sttEngine = FakeSpeechToTextEngine(),
            modelManager = modelManager,
            historyRepository = history
        ).execute(testAudioFile) {}

        io.mockk.coVerify(exactly = 1) { history.saveTranscription(any(), any(), 95) }
    }

    @Test
    fun `duration rounds to the nearest second`() {
        assertEquals(0, durationSeconds(0))
        assertEquals(0, durationSeconds(7_999))
        assertEquals(1, durationSeconds(8_000))
        assertEquals(61, durationSeconds(61L * 16000 + 100))
    }
}
