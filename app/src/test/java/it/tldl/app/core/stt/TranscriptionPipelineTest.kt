package it.tldl.app.core.stt

import it.tldl.app.core.audio.AudioProcessor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
    var isReleased = false

    override fun initialize(modelDirectory: File, language: String) {
        initializedWithDir = modelDirectory
        initializedWithLanguage = language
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

    private fun installWhisperBase() {
        val model = modelManager.getAvailableModels().first { it.id == "whisper-base" }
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
}
