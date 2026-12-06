package se.lixo.app.screenshots

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createPlatformSpeechRecognitionEngine
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.screens.map.MAP_LEVEL_NODE_TAG_PREFIX
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.screens.reading.ReadingActivityScreen
import se.lixo.app.ui.theme.LixoColors
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme
import java.io.File

import android.os.Environment

/**
 * Walks through every screen of the app with dummy data and saves a PNG of each one.
 *
 * Output: /sdcard/Download/lixo_screenshots/
 * Run via tools/screenshots/capture_screenshots.sh (builds, runs, and pulls the PNGs).
 */
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var outDir: File

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        AndroidPlatformContext.init(ctx)
        try {
            instrumentation.uiAutomation.executeShellCommand("appops set ${ctx.packageName} MANAGE_EXTERNAL_STORAGE allow")
            instrumentation.uiAutomation.executeShellCommand("appops set ${instrumentation.context.packageName} MANAGE_EXTERNAL_STORAGE allow")
        } catch (_: Throwable) {}
        val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        outDir = File(baseDir, "lixo_screenshots").apply {
            mkdirs()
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

    // --- Full app flow: profile select -> map -> avatar map (Avatar tab) -> wardrobe -> trophies -> parent gate/dashboard ---

    @Test
    fun mainFlow() {
        compose.setContent { LixoApp(repository = DummyData.populatedRepository()) }

        shot("01_profile_select")
        click(LixoStrings.MAP_PLAY_LEVEL_BTN) // tutorial already completed -> map
        shot("02_campaign_map")

        click(LixoStrings.NAV_AVATAR)
        shot("03_avatar_map")

        click(LixoStrings.AVATAR_MAP_DRESS_UP_BTN)
        shot("04_wardrobe")

        click(LixoStrings.NAV_TROPHIES)
        shot("05_trophies")

        click(LixoStrings.NAV_PARENT_SETTINGS)
        shot("06_parent_gate")
        val gateAnswer = MathEngine().generateParentGateChallenge(7).second.toString()
        compose.onNodeWithText(LixoStrings.PARENT_GATE_INPUT_LABEL).performTextInput(gateAnswer)
        click(LixoStrings.PARENT_GATE_OPEN_BTN)
        shot("07_parent_dashboard")
    }

    // --- Onboarding tutorial from a fresh install ---

    @Test
    fun tutorialFlow() {
        compose.setContent { LixoApp(repository = DummyData.freshRepository()) }

        shot("10_first_profile_setup")
        compose.onNode(hasSetTextAction()).performTextInput("Ella")
        click(LixoStrings.PROFILE_CREATE_BTN)
        shot("10b_map_after_first_profile")
        // doc/plans/088: the reading introduction shows the first time a reading level starts.
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_1").performScrollTo().performClick()
        compose.waitForIdle()
        click("STARTA BANA")
        shot("11_tutorial_intro")
        click(LixoStrings.TUTORIAL_MANUAL_FALLBACK_BTN)
        shot("12_tutorial_reading")
    }

    // --- Gameplay screens, rendered directly for a Swedish, a math and an English level ---

    @Test
    fun readingLevel() = renderLevel("level_1", "20_reading_level")

    @Test
    fun mathLevel() = renderLevel("level_2", "21_math_level")

    @Test
    fun englishLevel() = renderLevel("level_5", "22_english_level")

    private fun renderLevel(levelId: String, shotName: String) {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == levelId }
        val task = repo.tasksById.value.getValue(level.taskId)
        compose.setContent {
            Gameplay(repo, level, task)
        }
        shot(shotName)
    }

    @Composable
    private fun Gameplay(
        repo: LixoRepository,
        level: se.lixo.app.domain.model.CampaignLevel,
        task: se.lixo.app.domain.model.HomeworkTask
    ) {
        val stt = remember { createPlatformSpeechRecognitionEngine() }
        val tts = remember { createPlatformTextToSpeechEngine() }
        val content = repo.content.active.value
        LixoTheme {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(LixoColors.SkyBackgroundBottom)
                    .safeDrawingPadding()
            ) {
                if (task.type == se.lixo.app.domain.model.TaskType.READING) {
                    ReadingActivityScreen(
                        level = level,
                        task = task,
                        alignmentEngine = remember { ForcedAlignmentEngine() },
                        sttEngine = stt,
                        ttsEngine = tts,
                        showSwedishTtsButtons = false,
                        lookupDictionary = { repo.lookupDictionaryWord(it) },
                        onFinishReadingSession = { _, _ -> error("Not used in screenshot runs") },
                        content = content,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {}
                    )
                } else {
                    MathActivityScreen(
                        level = level,
                        task = task,
                        mathEngine = remember { MathEngine() },
                        ttsEngine = tts,
                        showSwedishTtsButtons = false,
                        onLogMathError = { _, _, _, _ -> },
                        onFinishMathSession = { _, _ -> error("Not used in screenshot runs") },
                        content = content,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {}
                    )
                }
            }
        }
    }
}
