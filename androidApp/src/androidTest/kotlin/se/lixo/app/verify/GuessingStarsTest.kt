package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.domain.content.MathChoices
import se.lixo.app.domain.engine.LevelCompletionOutcome
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.engine.MathSessionScoreResult
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.TaskType
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.screens.math.MATH_CHOICE_TAG_PREFIX
import se.lixo.app.ui.screens.math.MATH_FIRST_TRY_SUMMARY_TAG
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies plan 082 against the real [MathActivityScreen]: tapping every wrong choice first (fast
 * guessing) earns 1 star, no timed badge, and shows the first-try summary plus the accuracy tip;
 * answering everything right on the first try earns 3 stars and no tip.
 */
class GuessingStarsTest {

    @get:Rule
    val compose = createComposeRule()

    private val seed = 82L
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
        outDir = File(File(baseDir, "lixo_screenshots"), "verify082").apply { mkdirs() }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun stubOutcome(profile: ChildProfile, levelId: String, levelOrder: Int) = LevelCompletionOutcome(
        updatedProfile = profile,
        updatedLevelProgress = LevelProgress(
            profileId = profile.id,
            levelId = levelId,
            levelOrder = levelOrder,
            starsEarned = 1,
            completedInAiMode = false,
            bestTimeSeconds = 0,
            bestWpm = 0,
            completedTimedChallenge = false,
            timesCompleted = 1,
            updatedAtEpochMillis = 0L
        ),
        netNewStarsAwarded = 0,
        newlyUnlockedAvatarIds = emptyList(),
        newlyUnlockedRewards = emptyList(),
        giftOutcome = null,
        streakIncrementedToday = false
    )

    private fun mathLevelAndTask(repo: LixoRepository): Pair<CampaignLevel, HomeworkTask> {
        val tasks = repo.tasksById.value
        val level = repo.levels.value.sortedBy { it.order }.first {
            tasks[it.taskId]?.let { t -> t.type == TaskType.MATH && t.mathProblems.isNotEmpty() } == true
        }
        // Generous time so the run is always "fast": only accuracy decides the stars here.
        return level.copy(timeRequirementSeconds = 3_600) to tasks.getValue(level.taskId)
    }

    private fun playRun(guessWrongFirst: Boolean): Pair<MathSessionScoreResult, Int> {
        val repo = DummyData.populatedRepository()
        val (level, task) = mathLevelAndTask(repo)
        assertTrue(task.mathProblems.size >= 2)
        val shuffled = MathChoices.shuffleForTask(task.mathProblems, Random(seed))
        var score: MathSessionScoreResult? = null
        compose.setContent {
            val content = repo.content.active.value
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    MathActivityScreen(
                        level = level,
                        task = task,
                        mathEngine = remember { MathEngine() },
                        ttsEngine = createPlatformTextToSpeechEngine(),
                        showSwedishTtsButtons = false,
                        onLogMathError = { _, _, _, _ -> },
                        onFinishMathSession = { result, _ ->
                            score = result
                            stubOutcome(repo.profiles.value.first(), level.id, level.order)
                        },
                        content = content,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {},
                        choiceSeed = seed
                    )
                }
            }
        }
        shuffled.forEachIndexed { i, problem ->
            val correctIdx = problem.choices.indexOf(problem.correctAnswer)
            assertTrue(correctIdx >= 0 && problem.choices.size >= 2)
            if (guessWrongFirst) {
                problem.choices.indices.filter { it != correctIdx }.forEach { idx ->
                    compose.onNodeWithTag(MATH_CHOICE_TAG_PREFIX + idx).performScrollTo().performClick()
                    compose.onNodeWithText("Inte riktigt — prova igen!").assertExists()
                }
            }
            compose.onNodeWithTag(MATH_CHOICE_TAG_PREFIX + correctIdx).performScrollTo().performClick()
            if (i < shuffled.lastIndex) {
                compose.onNodeWithText("Snyggt jobbat!").assertExists()
                compose.onNodeWithText(LixoStrings.MATH_NEXT_PROBLEM_BTN.uppercase()).performClick()
            }
        }
        compose.waitUntil(5_000) { score != null }
        return score!! to shuffled.size
    }

    @Test
    fun guessingFast_givesOneStar() {
        val (score, total) = playRun(guessWrongFirst = true)
        assertEquals(1, score.starsEarned)
        assertEquals(0, score.firstTryCorrectCount)
        assertFalse(score.completedTimedChallenge)
        compose.onNodeWithTag(MATH_FIRST_TRY_SUMMARY_TAG).performScrollTo()
            .assertTextEquals(LixoStrings.mathFirstTrySummary(0, total))
        compose.onNodeWithText(LixoStrings.MATH_ACCURACY_TIP).performScrollTo().assertIsDisplayed()
        shot("082_guessing_one_star")
    }

    @Test
    fun allFirstTry_givesThreeStars() {
        val (score, total) = playRun(guessWrongFirst = false)
        assertEquals(3, score.starsEarned)
        assertEquals(total, score.firstTryCorrectCount)
        assertTrue(score.completedTimedChallenge)
        compose.onNodeWithTag(MATH_FIRST_TRY_SUMMARY_TAG).performScrollTo()
            .assertTextEquals(LixoStrings.mathFirstTrySummary(total, total))
        compose.onNodeWithText(LixoStrings.MATH_ACCURACY_TIP).assertDoesNotExist()
        shot("082_all_first_try")
    }
}
