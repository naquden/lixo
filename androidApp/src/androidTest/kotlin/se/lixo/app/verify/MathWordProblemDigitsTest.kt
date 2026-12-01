package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.domain.content.MathChoices
import se.lixo.app.domain.content.MathCurriculum
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.model.TaskType
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.screens.math.MATH_CHOICE_TAG_PREFIX
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies bug 077 (two-step math word problems no longer always have an answer ending in 5,
 * doc/plans/077-math-word-problem-answers-end-in-5.md) against the real [MathActivityScreen]
 * with the real level 96 task.
 */
class MathWordProblemDigitsTest {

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
        outDir = File(baseDir, "lixo_screenshots").apply { mkdirs() }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun twoStepWordProblems_answersHaveVariedLastDigits_andAreSolvable() {
        val repo = DummyData.populatedRepository()
        val tasks = repo.tasksById.value
        val order = MathCurriculum.orderForMathIndex(96)
        val level = repo.levels.value.first { it.order == order }
        val task = tasks.getValue(level.taskId)
        assertEquals(TaskType.MATH, task.type)
        assertTrue(task.mathProblems.isNotEmpty())

        val lastDigits = task.mathProblems.map { it.correctAnswer.toInt() % 10 }
        assertTrue(
            "level 96 answers should have at least 5 distinct last digits, was $lastDigits",
            lastDigits.distinct().size >= 5
        )

        val seed = 76L
        val problem = MathChoices.shuffleForTask(task.mathProblems, Random(seed)).first()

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
                        onFinishMathSession = { _, _ -> error("Not used in verify runs") },
                        content = content,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {},
                        choiceSeed = seed
                    )
                }
            }
        }

        compose.waitForIdle()

        compose.onNodeWithText(problem.promptSv).assertExists()

        assertEquals(4, problem.choices.size)
        for (i in 0 until 4) {
            compose.onNodeWithTag(MATH_CHOICE_TAG_PREFIX + i).assertExists()
        }
        val correctIndex = problem.choices.indexOf(problem.correctAnswer)
        assertTrue("correct answer ${problem.correctAnswer} not in ${problem.choices}", correctIndex >= 0)
        compose.onNodeWithTag(MATH_CHOICE_TAG_PREFIX + correctIndex).assertTextEquals(problem.correctAnswer)

        compose.onNodeWithTag(MATH_CHOICE_TAG_PREFIX + correctIndex).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Snyggt jobbat!").assertExists()

        shot("076_word_two_step")
    }
}
