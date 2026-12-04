package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.ReadingMode
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.RecognizedSpeechToken
import se.lixo.app.platform.SpeechRecognitionEngine
import se.lixo.app.platform.SttEngineState
import se.lixo.app.platform.SttProviderRank
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.components.geo.MAP_COUNTRY_TAG_PREFIX
import se.lixo.app.ui.screens.math.MATH_CHOICE_TAG_PREFIX
import se.lixo.app.ui.screens.math.MATH_MAP_LOADING_TAG
import se.lixo.app.ui.screens.math.MATH_PROMPT_TAG
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.screens.reading.ReadingActivityScreen
import se.lixo.app.ui.screens.wardrobe.WARDROBE_ITEM_GRID_TAG
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Plan 084: a curated set of marketing screenshots for the Google Play listing, captured on the
 * Pixel 10 emulator against the enriched [DummyData.populatedRepository] ("Saga" mock profile) —
 * mid-gameplay frames, not the onboarding or mode-picker screens the older
 * [se.lixo.app.screenshots.ScreenshotTest] stops at.
 *
 * Output: /sdcard/Download/lixo_screenshots/play_store/
 * Run via tools/screenshots/capture_play_store.sh (builds, runs, and pulls the PNGs).
 */
class PlayStoreScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var outDir: File

    private companion object {
        /** 2026-06-15T12:00:00Z: a date outside any holiday event, so no "God Jul!" banner. */
        const val PLAY_STORE_NOW_MILLIS = 1_781_524_800_000L
    }

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        AndroidPlatformContext.init(ctx)
        try {
            instrumentation.uiAutomation.executeShellCommand("appops set ${ctx.packageName} MANAGE_EXTERNAL_STORAGE allow")
            instrumentation.uiAutomation.executeShellCommand("appops set ${instrumentation.context.packageName} MANAGE_EXTERNAL_STORAGE allow")
        } catch (_: Throwable) {}
        // Note: @Before runs once per @Test method, so this must not delete the directory
        // (that would wipe PNGs written by earlier test methods in the same run). The remote
        // directory is cleared once, up front, by tools/screenshots/capture_play_store.sh.
        val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        outDir = File(baseDir, "lixo_screenshots/play_store").apply { mkdirs() }
    }

    /** Recognizer stub: never hears anything on its own; the test emits tokens by hand. */
    private class SilentSttEngine : SpeechRecognitionEngine {
        val tokens = MutableSharedFlow<List<RecognizedSpeechToken>>(extraBufferCapacity = 16)
        override val recognizedTokens: SharedFlow<List<RecognizedSpeechToken>> = tokens
        override val state: StateFlow<SttEngineState> = MutableStateFlow(SttEngineState.IDLE)
        override val lastLatencyMillis: StateFlow<Long> = MutableStateFlow(0L)
        override val activeProvider: SttProviderRank = SttProviderRank.SIMULATED_DETERMINISTIC

        override suspend fun requestMicrophonePermission(): Boolean = true
        override suspend fun startListening(languageIso: String, expectedWords: List<String>) {}
        override suspend fun stopListening() {}

        override suspend fun emitSimulatedWords(words: List<String>, confidence: Float) {
            tokens.emit(words.map { RecognizedSpeechToken(it, it, confidence, 0L) })
        }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun click(text: String) {
        val candidates = compose.onAllNodesWithText(text, substring = false, ignoreCase = true)
        val node = if (candidates.fetchSemanticsNodes().isNotEmpty()) {
            candidates.onFirst()
        } else {
            compose.onAllNodesWithText(text, substring = true, ignoreCase = true).onFirst()
        }
        try {
            node.performScrollTo()
        } catch (_: Throwable) {
            // Node is already visible or not inside a scrollable container (e.g. bottom bar)
        }
        node.performClick()
        compose.waitForIdle()
    }

    // --- 01: campaign map, worlds + Saga's progress ---
    // --- 07/08: wardrobe (curated gear) + Kompisbyn (friends), via the full app flow ---

    @Test
    fun mapWardrobeAndFriends() {
        compose.setContent {
            LixoApp(
                repository = DummyData.populatedRepository(),
                showDebugUi = false,
                nowMillis = { PLAY_STORE_NOW_MILLIS },
            )
        }

        click(LixoStrings.MAP_PLAY_LEVEL_BTN) // tutorial already completed -> map
        compose.onNodeWithText(LixoStrings.NAV_AVATAR).assertExists()
        shot("01_campaign_map")

        click(LixoStrings.NAV_AVATAR)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("friend_plot_friend_device_1", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("friend_plot_friend_device_1", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("friend_plot_friend_device_2", useUnmergedTree = true).assertExists()
        shot("08_friends")

        click(LixoStrings.AVATAR_MAP_DRESS_UP_BTN)
        compose.onNodeWithTag(WARDROBE_ITEM_GRID_TAG).assertExists()
        shot("07_wardrobe")
    }

    // --- 02: a live, mid-story reading screen (highlighted word), not the AI/self mode picker ---

    @Test
    fun readingStory() {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == "level_1" }
        val task = repo.tasksById.value.getValue(level.taskId)
        val words = ForcedAlignmentEngine()
            .startSession(task.textContent ?: "", ReadingMode.AI_LISTENING, false)
            .words
        val stt = SilentSttEngine()

        compose.setContent {
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    ReadingActivityScreen(
                        level = level,
                        task = task,
                        alignmentEngine = remember { ForcedAlignmentEngine() },
                        sttEngine = stt,
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = false,
                        lookupDictionary = { repo.lookupDictionaryWord(it) },
                        onFinishReadingSession = { _, _ -> error("Not used in screenshot runs") },
                        content = repo.content.active.value,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {}
                    )
                }
            }
        }

        compose.onNodeWithText("STARTA LÄSNING").performScrollTo()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText("STARTA LÄSNING").performClick()
            compose.mainClock.advanceTimeBy(50)
            // Child has read the first dozen words: they turn green, the next one is highlighted.
            compose.runOnIdle {
                stt.tokens.tryEmit(
                    words.take(12).map { RecognizedSpeechToken(it.displayText, it.normalizedText, 0.96f, 0L) }
                )
            }
            compose.mainClock.advanceTimeBy(800)
            compose.waitForIdle()
            compose.onNodeWithTag("reading_word_0").assertExists()
            compose.onNodeWithText(LixoStrings.READING_MODE_SELECT_TITLE).assertDoesNotExist()
            shot("02_reading_story")
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    // --- 03/04/05/06/09: live math / English / flag / world-map / clock-math questions ---
    // Math campaign ids: math index n → order via MathCurriculum.orderForMathIndex
    // (n=10 → level_24; first clock stage n=31 → level_76).

    @Test
    fun mathQuestion() = renderQuestion("level_24", "03_math_question")

    @Test
    fun mathClockQuestion() {
        // First clock stage is math n=31 → level_76, but the first 2 items are a subtraction
        // review (repStageId). Put a real clock problem first so the analog face is on screen.
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == "level_76" }
        val base = repo.tasksById.value.getValue(level.taskId)
        val clockFirst = base.mathProblems.filter { it.visualClockHour != null } +
            base.mathProblems.filter { it.visualClockHour == null }
        require(clockFirst.any { it.visualClockHour != null }) {
            "level_76 should include clock problems"
        }
        setQuestionContent(repo, level, base.copy(mathProblems = clockFirst))

        compose.onNodeWithTag(MATH_PROMPT_TAG).assertExists()
        compose.onNodeWithTag(MATH_CHOICE_TAG_PREFIX + "0").assertExists()
        compose.onNodeWithText("Vad är klockan?", substring = true).assertExists()
        shot("09_math_clock")
    }

    @Test
    fun englishQuestion() = renderQuestion("level_5", "04_english_question")

    @Test
    fun flagsQuestion() {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == "level_161" }
        val task = repo.tasksById.value.getValue(level.taskId)
        setQuestionContent(repo, level, task)

        compose.onNodeWithTag(MATH_PROMPT_TAG).assertExists()
        compose.onNodeWithText("Vilken flagga har", substring = true).assertExists()
        compose.onAllNodesWithContentDescription(LixoStrings.FLAG_CHOICE_A11Y).assertCountEquals(4)
        shot("05_flags")
    }

    @Test
    fun worldMapQuestion() {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == "level_191" }
        val baseTask = repo.tasksById.value.getValue(level.taskId)
        // Ask about Sverige first so the Nordic crop with a familiar country is on screen.
        val task = baseTask.copy(
            mapQuestions = baseTask.mapQuestions.sortedBy { if (it.countryIso2 == "se") 0 else 1 }
        )
        setQuestionContent(repo, level, task)

        compose.waitUntil(30_000) {
            compose.onAllNodesWithTag(MAP_COUNTRY_TAG_PREFIX + "se").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(MATH_MAP_LOADING_TAG).assertDoesNotExist()
        compose.onNodeWithText("Klicka på Sverige på kartan!").assertExists()
        shot("06_world_map")
    }

    private fun renderQuestion(
        levelId: String,
        shotName: String,
        extraAssert: (() -> Unit)? = null
    ) {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == levelId }
        val task = repo.tasksById.value.getValue(level.taskId)
        setQuestionContent(repo, level, task)

        compose.onNodeWithTag(MATH_PROMPT_TAG).assertExists()
        compose.onNodeWithTag(MATH_CHOICE_TAG_PREFIX + "0").assertExists()
        extraAssert?.invoke()
        shot(shotName)
    }

    private fun setQuestionContent(
        repo: LixoRepository,
        level: CampaignLevel,
        task: HomeworkTask,
        choiceSeed: Long = 37L
    ) {
        compose.setContent {
            val content = repo.content.active.value
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    MathActivityScreen(
                        level = level,
                        task = task,
                        mathEngine = remember { MathEngine() },
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = false,
                        onLogMathError = { _, _, _, _ -> },
                        onFinishMathSession = { _, _ -> error("Not used in screenshot runs") },
                        content = content,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {},
                        choiceSeed = choiceSeed
                    )
                }
            }
        }
        compose.waitForIdle()
    }
}
