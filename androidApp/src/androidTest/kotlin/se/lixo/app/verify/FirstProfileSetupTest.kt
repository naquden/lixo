package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.screenshots.FakeCloudGateway
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.screens.map.MAP_LEVEL_NODE_TAG_PREFIX
import se.lixo.app.ui.theme.LixoStrings

/**
 * Verifies feature 006 (no dummy profile in release, doc/plans/006-no-dummy-profile-in-release.md):
 * a release-style repo starts on [se.lixo.app.ui.screens.onboarding.FirstProfileSetupScreen], and
 * creating a profile there lands on the map (doc/plans/088: the reading introduction now runs the
 * first time a reading level starts), while a debug-style repo still seeds
 * "Saga" and skips the setup screen entirely.
 */
class FirstProfileSetupTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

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

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun releaseRepo_showsSetupScreen_createProfileLandsOnMap() {
        val repo = LixoRepository(FakeCloudGateway(), lexiconCache = null, isDebugBuild = false, profileStore = null, content = TestContent.repository)
        compose.setContent { LixoApp(repository = repo) }

        compose.onNodeWithText(LixoStrings.FIRST_PROFILE_TITLE).assertExists()
        compose.onNodeWithText(LixoStrings.FIRST_PROFILE_SUBTITLE).assertExists()
        compose.onNodeWithText("Saga").assertDoesNotExist()

        compose.onNodeWithText(LixoStrings.PROFILE_CREATE_BTN).assertIsNotEnabled()
        compose.onNodeWithText(LixoStrings.PROFILE_CREATE_BTN).performClick()
        assertTrue(repo.profiles.value.isEmpty())
        shot("006_01_first_profile_setup")

        compose.onNode(hasSetTextAction()).performTextInput("Ella")
        compose.onNodeWithText("7").performClick()
        compose.onNodeWithText(LixoStrings.PROFILE_CREATE_BTN).assertIsEnabled().performClick()
        compose.waitForIdle()

        val created = repo.profiles.value.single()
        assertEquals("Ella", created.displayName)
        assertEquals(7, created.ageYears)
        assertTrue(!created.tutorialCompleted)
        assertEquals(created.id, repo.activeProfileId.value)

        compose.onNodeWithText(LixoStrings.FIRST_PROFILE_TITLE).assertDoesNotExist()
        // doc/plans/088: the reading introduction no longer runs on first app open; the child
        // lands on the map and sees it the first time a reading level is started.
        compose.onNodeWithText(LixoStrings.TUTORIAL_WELCOME_TITLE).assertDoesNotExist()
        compose.onNodeWithText(LixoStrings.TUTORIAL_ALLOW_MIC_BTN.uppercase()).assertDoesNotExist()
        compose.onNodeWithText(LixoStrings.NAV_LEARN).assertExists()
        compose.onAllNodesWithText(LixoStrings.WORLD_SWEDISH_TITLE).onFirst().assertExists()
        assertTrue(!repo.profiles.value.single().tutorialCompleted)
        shot("006_02_map_after_first_profile")

        pressBack() // MAP_HOME -> profile selection
        compose.waitForIdle()

        compose.onNodeWithText(LixoStrings.PROFILE_SELECT_TITLE).assertExists()
        compose.onNodeWithText("Ella").assertExists()
        compose.onNodeWithText("Saga").assertDoesNotExist()
        shot("006_03_profile_list_ella")
    }

    private fun createFirstProfile(repo: LixoRepository, skippable: Boolean) {
        compose.onNode(hasSetTextAction()).performTextInput("Ella")
        compose.onNodeWithText("7").performClick()
        compose.onNodeWithText(LixoStrings.PROFILE_CREATE_BTN).assertIsEnabled().performClick()
        compose.waitForIdle()
        if (skippable) {
            val created = repo.profiles.value.single()
            compose.runOnUiThread { repo.updateProfile(created.copy(tutorialSkippableByParent = true)) }
            compose.waitForIdle()
        }
        compose.onNodeWithText(LixoStrings.NAV_LEARN).assertExists()
    }

    private fun startLevel(levelId: String) {
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + levelId).performScrollTo().performClick()
        compose.waitForIdle()
        // The level sheet's start button is the hard-coded "STARTA BANA" (CampaignMapScreen.kt).
        compose.onNodeWithText("STARTA BANA").performClick()
        compose.waitForIdle()
    }

    @Test
    fun firstMathLevel_opensWithoutReadingIntroduction() {
        val repo = LixoRepository(FakeCloudGateway(), lexiconCache = null, isDebugBuild = false, profileStore = null, content = TestContent.repository)
        compose.setContent { LixoApp(repository = repo) }
        createFirstProfile(repo, skippable = true)

        val mathLevel = repo.levels.value.filter { it.subject == Subject.MATH }.minByOrNull { it.order }!!
        compose.onNodeWithText(LixoStrings.WORLD_MATH_TITLE).performClick()
        compose.waitForIdle()
        startLevel(mathLevel.id)

        // Fullscreen math activity: no map bottom bar, and no reading introduction.
        compose.onNodeWithText(LixoStrings.TUTORIAL_WELCOME_TITLE).assertDoesNotExist()
        compose.onNodeWithText(LixoStrings.NAV_LEARN).assertDoesNotExist()
        assertTrue(!repo.profiles.value.single().tutorialCompleted)
    }

    @Test
    fun firstReadingLevel_showsIntroduction_thenSkipEntersReadingActivity() {
        val repo = LixoRepository(FakeCloudGateway(), lexiconCache = null, isDebugBuild = false, profileStore = null, content = TestContent.repository)
        compose.setContent { LixoApp(repository = repo) }
        createFirstProfile(repo, skippable = true)

        val readingLevel = repo.levels.value
            .filter { it.subject == Subject.SWEDISH && repo.tasksById.value[it.taskId]?.type == TaskType.READING }
            .minByOrNull { it.order }!!
        startLevel(readingLevel.id)

        compose.onNodeWithText(LixoStrings.TUTORIAL_WELCOME_TITLE).assertExists()
        compose.onNodeWithText(LixoStrings.TUTORIAL_ALLOW_MIC_BTN.uppercase()).assertExists()
        compose.onNodeWithText(LixoStrings.READING_SIMULATE_VOICE_BTN.uppercase()).assertDoesNotExist()
        shot("088_01_reading_introduction")

        compose.onNodeWithText(LixoStrings.TUTORIAL_SKIP_BTN).performScrollTo().performClick()
        compose.waitForIdle()

        assertTrue(repo.profiles.value.single().tutorialCompleted)
        compose.onNodeWithText(LixoStrings.TUTORIAL_WELCOME_TITLE).assertDoesNotExist()
        compose.onNodeWithText(readingLevel.title).assertExists()
        shot("088_02_reading_activity_after_intro")
    }

    @Test
    fun debugRepo_seedsSaga_skipsSetupScreen() {
        val repo = LixoRepository(FakeCloudGateway(), lexiconCache = null, isDebugBuild = true, profileStore = null, content = TestContent.repository)
        compose.setContent { LixoApp(repository = repo) }

        compose.onNodeWithText(LixoStrings.PROFILE_SELECT_TITLE).assertExists()
        compose.onNodeWithText("Saga").assertExists()
        compose.onNodeWithText(LixoStrings.FIRST_PROFILE_TITLE).assertDoesNotExist()

        assertTrue(repo.profiles.value.single().tutorialCompleted)
        assertTrue(repo.unlockedItemIds.value.contains(repo.content.active.value.dropRules.tutorialRewardItemId))
        shot("006_04_debug_saga")
    }
}
