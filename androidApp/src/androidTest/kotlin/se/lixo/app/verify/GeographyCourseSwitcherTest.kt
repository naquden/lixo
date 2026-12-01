package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.domain.content.CourseBonusCurriculum
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.Course
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.Subject
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.screens.map.CampaignMapScreen
import se.lixo.app.ui.screens.map.MAP_LEVEL_NODE_TAG_PREFIX
import se.lixo.app.ui.screens.map.WORLD_COURSE_CHIP_TAG_PREFIX
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies plan 079's Flaggor / Kartan switcher on the Geography world page of the real
 * [CampaignMapScreen] with the real seeded levels and courses.
 */
class GeographyCourseSwitcherTest {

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
        } catch (_: Throwable) {}
        val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        outDir = File(baseDir, "lixo_screenshots/verify079").apply { mkdirs() }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun progress(level: CampaignLevel, stars: Int) = LevelProgress(
        profileId = "p1",
        levelId = level.id,
        levelOrder = level.order,
        starsEarned = stars,
        bestTimeSeconds = 25,
        bestWpm = 0,
        completedInAiMode = true
    )

    private fun setScreen(
        repo: se.lixo.app.data.repository.LixoRepository,
        progressByLevelId: Map<String, LevelProgress>,
        courses: List<Course> = repo.courses.value
    ) {
        val profile = repo.profiles.value.first()
        compose.setContent {
            LixoTheme {
                CampaignMapScreen(
                    profile = profile,
                    levels = repo.levels.value,
                    progressByLevelId = progressByLevelId,
                    content = repo.content.active.value,
                    progressionEngine = ProgressionAndGiftEngine(),
                    ttsEngine = createPlatformTextToSpeechEngine(),
                    showSwedishTtsButtons = false,
                    selectedSubject = Subject.GEOGRAPHY,
                    onSelectSubject = {},
                    onSelectLevel = {},
                    onSwitchProfileClick = {},
                    courses = courses
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun chipsSwitchPath_mapCourseUnlockedWithZeroFlagProgress() {
        val repo = DummyData.populatedRepository()
        setScreen(repo, progressByLevelId = emptyMap())

        // Default: the Flaggor path, with both chips and their own star counters.
        compose.onNodeWithTag(WORLD_COURSE_CHIP_TAG_PREFIX + "course_geo_1").assertIsDisplayed()
        compose.onNodeWithTag(WORLD_COURSE_CHIP_TAG_PREFIX + "course_geo_2").assertIsDisplayed()
        compose.onNodeWithText("Flaggor").assertExists()
        compose.onNodeWithText("Kartan").assertExists()
        compose.onAllNodesWithText("0/90 stjärnor").assertCountEquals(2)
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_161").assertIsEnabled()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_191").assertDoesNotExist()
        shot("079_switcher_flaggor")

        // Kartan: the map course restarts at "Bana 1", unlocked although flag level 1 has no stars.
        compose.onNodeWithTag(WORLD_COURSE_CHIP_TAG_PREFIX + "course_geo_2").performClick()
        compose.waitForIdle()
        val mapLevel1 = compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_191")
        mapLevel1.assertIsDisplayed()
        mapLevel1.assertContentDescriptionEquals("Bana 1")
        mapLevel1.assertIsEnabled()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_192").assertIsNotEnabled()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_161").assertDoesNotExist()
        shot("079_switcher_kartan")

        // And back again.
        compose.onNodeWithTag(WORLD_COURSE_CHIP_TAG_PREFIX + "course_geo_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_161").assertIsDisplayed()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + "level_191").assertDoesNotExist()
    }

    @Test
    fun chipStarCounters_arePerCourse() {
        val repo = DummyData.populatedRepository()
        val flag161 = repo.levels.value.first { it.id == "level_161" }
        val map191 = repo.levels.value.first { it.id == "level_191" }
        setScreen(
            repo,
            progressByLevelId = mapOf(
                flag161.id to progress(flag161, 3),
                map191.id to progress(map191, 1)
            )
        )

        compose.onAllNodesWithText("3/90 stjärnor").assertCountEquals(1)
        compose.onAllNodesWithText("1/90 stjärnor").assertCountEquals(1)
    }

    @Test
    fun mapCourseBonusNode_isOnMapPath_andFlagBonusIsNot() {
        val repo = DummyData.populatedRepository()
        val mapLevels = repo.levels.value.filter { it.courseId == "course_geo_2" }
        assertEquals(30, mapLevels.size)
        setScreen(repo, progressByLevelId = mapLevels.associate { it.id to progress(it, 1) })

        compose.onNodeWithTag(WORLD_COURSE_CHIP_TAG_PREFIX + "course_geo_2").performClick()
        val bonusTag = MAP_LEVEL_NODE_TAG_PREFIX + CourseBonusCurriculum.bonusLevelId("course_geo_2")
        compose.waitUntil(10_000) {
            try {
                compose.onNodeWithTag(bonusTag).assertIsDisplayed()
                true
            } catch (_: Throwable) {
                false
            }
        }
        compose.onNodeWithTag(bonusTag).assertIsEnabled()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + CourseBonusCurriculum.bonusLevelId("course_geo_1")).assertDoesNotExist()
    }
}
