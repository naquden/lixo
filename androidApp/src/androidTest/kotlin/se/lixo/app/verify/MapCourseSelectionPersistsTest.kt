package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.screens.map.MAP_LEVEL_NODE_TAG_PREFIX
import se.lixo.app.ui.screens.map.WORLD_COURSE_CHIP_TAG_PREFIX
import se.lixo.app.ui.screens.math.MATH_PROMPT_TAG
import se.lixo.app.ui.theme.LixoStrings

/**
 * Verifies plan 083 against the real [LixoApp]: the Kartan course chosen on the Geography world is
 * still selected after playing a level and after switching bottom-nav tabs.
 */
class MapCourseSelectionPersistsTest {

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
        outDir = File(baseDir, "lixo_screenshots/verify083").apply { mkdirs() }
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
        compose.waitForIdle()
    }

    private fun enterGeographyMap() {
        compose.setContent { LixoApp(repository = DummyData.populatedRepository(geographyLevelsDone = 0)) }
        compose.waitForIdle()
        compose.onAllNodesWithText(LixoStrings.MAP_PLAY_LEVEL_BTN, ignoreCase = true).onFirst().performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText(LixoStrings.WORLD_GEOGRAPHY_TITLE).onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(WORLD_COURSE_CHIP_TAG_PREFIX + "course_geo_1").assertIsDisplayed()
    }

    private fun selectKartan() {
        compose.onNodeWithTag(WORLD_COURSE_CHIP_TAG_PREFIX + "course_geo_2").performClick()
        compose.waitForIdle()
        assertKartanSelected()
    }

    private fun assertKartanSelected() {
        compose.waitForIdle()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_191").assertIsDisplayed()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_161").assertDoesNotExist()
    }

    @Test
    fun kartanSelection_survivesPlayingALevel() {
        enterGeographyMap()
        selectKartan()

        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_191").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("STARTA BANA").performClick()
        compose.waitUntil(30_000) {
            compose.onAllNodesWithTag(MATH_PROMPT_TAG).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Klicka på", substring = true).assertExists()

        pressBack()
        assertKartanSelected()
        shot("083_kartan_after_level")
    }

    @Test
    fun kartanSelection_survivesTabSwitch() {
        enterGeographyMap()
        selectKartan()

        compose.onNodeWithText(LixoStrings.NAV_AVATAR).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(LixoStrings.AVATAR_MAP_TITLE).assertExists()

        compose.onNodeWithText(LixoStrings.NAV_LEARN).performClick()
        assertKartanSelected()
        shot("083_kartan_after_tab_switch")
    }
}
