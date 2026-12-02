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
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.domain.content.GeographyCountries
import se.lixo.app.domain.content.GeographyMapCurriculum
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.TaskType
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.components.geo.MAP_COUNTRY_TAG_PREFIX
import se.lixo.app.ui.components.geo.MAP_NEIGHBOURS_CARD_TAG
import se.lixo.app.ui.components.geo.MAP_PICKER_TAG
import se.lixo.app.ui.components.geo.MAP_WRONG_CAPTION_TAG
import se.lixo.app.ui.screens.math.MATH_MAP_LOADING_TAG
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies plan 079's "Klicka på <land> på kartan!" challenge against the real
 * [MathActivityScreen] and [se.lixo.app.ui.components.geo.CountryMapPicker], using the real
 * seeded map-course levels and the bundled `world_map.json`.
 */
class GeographyMapChallengeTest {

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

    /** The seeded map level [orderId] with the question about [firstIso2] moved to the front. */
    private fun levelAndTask(orderId: String, firstIso2: String): Pair<CampaignLevel, HomeworkTask> {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == orderId }
        val task = repo.tasksById.value.getValue(level.taskId)
        assertEquals(TaskType.GEOGRAPHY_MAP, task.type)
        assertEquals(
            GeographyMapCurriculum.questionCount(level.order - GeographyMapCurriculum.FIRST_ORDER + 1),
            task.mapQuestions.size
        )
        return level to task.copy(
            mapQuestions = task.mapQuestions.sortedBy { if (it.countryIso2 == firstIso2) 0 else 1 }
        )
    }

    private fun setScreen(level: CampaignLevel, task: HomeworkTask) {
        val repo = DummyData.populatedRepository()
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
                        onCloseToMap = {}
                    )
                }
            }
        }
    }

    private fun ComposeContentTestRule.awaitMapLoaded(iso2: String) {
        waitUntil(30_000) {
            onAllNodesWithTag(MAP_COUNTRY_TAG_PREFIX + iso2).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(MATH_MAP_LOADING_TAG).assertDoesNotExist()
    }

    @Test
    fun nordenLevel_wrongTapShowsCaption_correctTapShowsNeighbours() {
        val (level, task) = levelAndTask("level_191", firstIso2 = "se")
        assertEquals("norden", task.mapQuestions.first().viewportId)
        setScreen(level, task)
        compose.awaitMapLoaded("se")

        compose.onNodeWithText("Klicka på Sverige på kartan!").assertExists()
        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "dk").assertExists()

        // Wrong tap: Danmark turns red and the caption names it; Sverige is not revealed.
        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "dk").performScrollTo().performClick()
        compose.onNodeWithText("Inte riktigt — prova igen!").assertExists()
        compose.onNodeWithText("Snyggt jobbat!").assertDoesNotExist()
        compose.onNodeWithTag(MAP_WRONG_CAPTION_TAG).assertExists()
        compose.onNodeWithText("Det där är Danmark.").assertExists()
        compose.onNodeWithText("Sverige ligger i", substring = true).assertExists()
        shot("079_map_wrong")

        // Second wrong tap reveals hint 2 ("Titta inom ringen!").
        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "ee").performScrollTo().performClick()
        compose.onNodeWithText("Det där är Estland.").assertExists()
        compose.onNodeWithText("Titta inom ringen!", substring = true).assertExists()

        // Correct tap: neighbours are named in the feedback card, and the level moves on.
        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "se").performScrollTo().performClick()
        compose.onNodeWithText("Snyggt jobbat!").assertExists()
        compose.onNodeWithTag(MAP_NEIGHBOURS_CARD_TAG).assertExists()
        compose.onNodeWithText("Grannländer: Finland och Norge.").assertExists()
        compose.onNodeWithTag(MAP_WRONG_CAPTION_TAG).assertDoesNotExist()
        shot("079_map_correct_neighbours")

        compose.onNodeWithText(LixoStrings.MATH_NEXT_PROBLEM_BTN.uppercase()).performClick()
        val next = task.mapQuestions[1]
        val nextName = GeographyCountries.byIso(next.countryIso2).nameSv
        compose.onNodeWithText("Klicka på $nextName på kartan!").assertExists()
    }

    @Test
    fun microStateLevel_vatikanstatenMarkerIsTappable() {
        // The level that teaches the micro-states on the zoomed-in Alps/Italy crop (EUROPE_MICRO).
        val vaIdx = GeographyMapCurriculum.LEVELS.indexOfFirst { "va" in it.newCountries } + 1
        val (level, task) = levelAndTask("level_${GeographyMapCurriculum.orderForIndex(vaIdx)}", firstIso2 = "va")
        assertTrue(task.mapQuestions.all { it.viewportId == "europe_micro" })
        setScreen(level, task)
        compose.awaitMapLoaded("va")

        compose.onNodeWithText("Klicka på Vatikanstaten på kartan!").assertExists()

        // San Marino is a dot on this map, tapped through its marker zone.
        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "sm").performScrollTo().performClick()
        compose.onNodeWithText("Det där är San Marino.").assertExists()

        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "va").performScrollTo().performClick()
        compose.onNodeWithText("Snyggt jobbat!").assertExists()
        compose.onNodeWithText("Grannländer: Italien.").assertExists()
        shot("079_map_micro_vatikanstaten")
    }

    @Test
    fun islandCountry_feedbackExplainsNoLandNeighbours() {
        val (level, task) = levelAndTask("level_191", firstIso2 = "is")
        assertEquals("norden_wide", task.mapQuestions.first().viewportId)
        setScreen(level, task)
        compose.awaitMapLoaded("is")

        // Island is asked on the zoomed-out crop, so the British Isles and Scandinavia are in view too.
        compose.onNodeWithText("Klicka på Island på kartan!").assertExists()
        listOf("gb", "de", "se").forEach { compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + it).assertExists() }
        shot("081_norden_wide_island")

        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "is").performScrollTo().performClick()
        compose.onNodeWithText("Snyggt jobbat!").assertExists()
        compose.onNodeWithText("Island har inga grannländer på land – landet omges av hav.").assertExists()
    }

    @Test
    fun nordenLevel_danmarkFullyVisibleOnLandFocusedMap() {
        val (level, task) = levelAndTask("level_191", firstIso2 = "dk")
        assertEquals("norden", task.mapQuestions.first().viewportId)
        setScreen(level, task)
        compose.awaitMapLoaded("dk")
        compose.onNodeWithText("Klicka på Danmark på kartan!").assertExists()
        listOf("dk", "lt", "no").forEach { compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + it).assertExists() }
        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "is").assertDoesNotExist()
        val picker = compose.onNodeWithTag(MAP_PICKER_TAG).getUnclippedBoundsInRoot()
        val denmark = compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "dk").getUnclippedBoundsInRoot()
        assertTrue(
            "Danmark $denmark is outside the map $picker",
            denmark.left >= picker.left && denmark.right <= picker.right && denmark.top >= picker.top
        )
        assertTrue("Danmark $denmark is on the bottom edge of the map $picker", denmark.bottom <= picker.bottom - 16.dp)
        shot("081_norden_danmark")
        compose.onNodeWithText(LixoStrings.MATH_HINT_BTN).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun nordenLevel2_reviewsNordicOnWideMap() {
        val (level, task) = levelAndTask("level_192", firstIso2 = "ee")
        assertEquals("norden_wide", task.mapQuestions.first().viewportId)
        assertTrue(task.mapQuestions.all { it.viewportId == "norden_wide" })
        assertEquals(
            setOf("se", "no", "dk", "fi", "is", "ee", "lv", "lt"),
            task.mapQuestions.map { it.countryIso2 }.toSet()
        )
        setScreen(level, task)
        compose.awaitMapLoaded("ee")

        compose.onNodeWithText("Klicka på Estland på kartan!").assertExists()
        listOf("is", "se").forEach { compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + it).assertExists() }
        shot("082_level2_norden_wide")
    }

    @Test
    fun asiaLevel_russiaOnAsiaMap() {
        val (level, task) = levelAndTask("level_206", firstIso2 = "ru")
        assertEquals("asia", task.mapQuestions.first().viewportId)
        setScreen(level, task)
        compose.awaitMapLoaded("ru")

        compose.onNodeWithText("Klicka på Ryssland på kartan!").assertExists()
        listOf("cn", "jp", "mn").forEach { compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + it).assertExists() }
        shot("082_asia_russia")

        compose.onNodeWithTag(MAP_COUNTRY_TAG_PREFIX + "ru").performScrollTo().performClick()
        compose.onNodeWithText("Snyggt jobbat!").assertExists()
    }
}
