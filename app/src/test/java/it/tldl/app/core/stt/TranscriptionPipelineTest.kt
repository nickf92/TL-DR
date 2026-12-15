package it.tldl.app.core.stt

import it.tldl.app.core.audio.AudioProcessor
import it.tldl.app.core.service.TranscriptionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    var processAudioFileCalled = false
    override suspend fun processAudioFile(file: File): ShortArray {
        processAudioFileCalled = true
        return ShortArray(16000) { 0 }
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

    override fun transcribeStream(
        samples: ShortArray,
        onProgress: (progressPercent: Int, partialText: String) -> Unit
    ): String {
        onProgress(50, result)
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

        assertTrue(caughtException is IllegalStateException)
        assertTrue(fakeSttEngine.isReleased)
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
            override fun transcribeStream(
                samples: ShortArray,
                onProgress: (progressPercent: Int, partialText: String) -> Unit
            ): String {
                for (i in 0 until 5) {
                    chunksDone++
                    if (i == 1) job.cancel() // the user cancels during the second chunk
                    onProgress(20 + 15 * i, "pezzo $i")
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
}
