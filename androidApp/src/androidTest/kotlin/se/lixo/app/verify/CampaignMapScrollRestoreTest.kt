package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.Subject
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.screens.map.MAP_LEVEL_NODE_TAG_PREFIX
import se.lixo.app.ui.screens.map.MAP_WORLD_PATH_LIST_TAG_PREFIX
import se.lixo.app.ui.theme.LixoStrings

/**
 * Verifies plan 090 against the real [LixoApp]:
 * - Returning from a level restores the exact scroll position the child left.
 * - Entering the map fresh (via "Lär dig" tab or profile select) resets to the suggested level.
 * - On a fully starred world, the map scrolls to the earliest lowest-star level while START stays
 *   on the last level.
 */
class CampaignMapScrollRestoreTest {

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
        outDir = File(baseDir, "lixo_screenshots/verify090").apply { mkdirs() }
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

    private fun swedishLevels(repo: LixoRepository): List<CampaignLevel> =
        repo.levels.value.filter { it.subject == Subject.SWEDISH }.sortedBy { it.order }

    /**
     * Populates the first 20 Swedish levels so the suggested level (index 20) is far below
     * the first level (index 0) and both cannot be on screen simultaneously.
     */
    private fun repoWithTwentySwedishDone(): Pair<LixoRepository, List<CampaignLevel>> {
        val repo = DummyData.populatedRepository()
        val profileId = repo.profiles.value.first().id
        val swedish = swedishLevels(repo)
        swedish.take(20).forEach { level ->
            repo.saveLevelProgress(
                LevelProgress(
                    profileId = profileId,
                    levelId = level.id,
                    levelOrder = level.order,
                    starsEarned = 2,
                    completedInAiMode = true,
                    bestTimeSeconds = 40,
                    bestWpm = 50
                )
            )
        }
        return repo to swedish
    }

    private fun enterSwedishMap(repo: LixoRepository, expectedSuggestedId: String) {
        compose.setContent { LixoApp(repository = repo) }
        compose.waitForIdle()
        compose.onAllNodesWithText(LixoStrings.MAP_PLAY_LEVEL_BTN, ignoreCase = true).onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + expectedSuggestedId).assertIsDisplayed()
    }

    private fun scrollToEarlyLevelAndReturn(earlyLevelId: String) {
        compose.onNodeWithTag(MAP_WORLD_PATH_LIST_TAG_PREFIX + Subject.SWEDISH.name)
            .performScrollToNode(hasTestTag(MAP_LEVEL_NODE_TAG_PREFIX + earlyLevelId))
        compose.waitForIdle()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + earlyLevelId).assertIsDisplayed()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + earlyLevelId).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("STARTA BANA").performClick()
        compose.waitForIdle()
        // Wait briefly until we leave the map (level screen is shown).
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MAP_WORLD_PATH_LIST_TAG_PREFIX + Subject.SWEDISH.name)
                .fetchSemanticsNodes().isEmpty()
        }
        pressBack()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(MAP_WORLD_PATH_LIST_TAG_PREFIX + Subject.SWEDISH.name)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    @Test
    fun backFromLevel_restoresScroll() {
        val (repo, swedish) = repoWithTwentySwedishDone()
        val earlyId = swedish.first().id
        val suggestedId = swedish[20].id

        enterSwedishMap(repo, suggestedId)
        scrollToEarlyLevelAndReturn(earlyId)

        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + earlyId).assertIsDisplayed()
        assertTrue(
            "Suggested node $suggestedId should be off-screen after restoring scroll to $earlyId",
            compose.onAllNodesWithTag(MAP_LEVEL_NODE_TAG_PREFIX + suggestedId).fetchSemanticsNodes().isEmpty()
        )
        shot("090_back_from_level_restores_scroll")
    }

    @Test
    fun learnTab_resetsToSuggested() {
        val (repo, swedish) = repoWithTwentySwedishDone()
        val earlyId = swedish.first().id
        val suggestedId = swedish[20].id

        enterSwedishMap(repo, suggestedId)
        scrollToEarlyLevelAndReturn(earlyId)
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + earlyId).assertIsDisplayed()

        compose.onNodeWithText(LixoStrings.NAV_AVATAR).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(LixoStrings.AVATAR_MAP_TITLE).assertExists()

        compose.onNodeWithText(LixoStrings.NAV_LEARN).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + suggestedId).assertIsDisplayed()
        shot("090_learn_tab_resets_to_suggested")
    }

    @Test
    fun profileSelect_resetsToSuggested() {
        val (repo, swedish) = repoWithTwentySwedishDone()
        val profileName = repo.profiles.value.first().displayName
        val earlyId = swedish.first().id
        val suggestedId = swedish[20].id

        enterSwedishMap(repo, suggestedId)
        scrollToEarlyLevelAndReturn(earlyId)
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + earlyId).assertIsDisplayed()

        // Open profile select via the HUD profile chip.
        compose.onNodeWithText(profileName).performClick()
        compose.waitForIdle()
        // Re-enter the map via onEnterMap.
        compose.onAllNodesWithText(LixoStrings.MAP_PLAY_LEVEL_BTN, ignoreCase = true).onFirst().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + suggestedId).assertIsDisplayed()
        shot("090_profile_select_resets_to_suggested")
    }

    @Test
    fun fullyStarredWorld_scrollsToFewestStars_startStaysOnLast() {
        val repo = DummyData.populatedRepository()
        val profileId = repo.profiles.value.first().id
        val swedish = swedishLevels(repo)
        val oneStarLevel = swedish[2]
        val lastLevel = swedish.last()

        swedish.forEach { level ->
            repo.saveLevelProgress(
                LevelProgress(
                    profileId = profileId,
                    levelId = level.id,
                    levelOrder = level.order,
                    starsEarned = if (level.id == oneStarLevel.id) 1 else 3,
                    completedInAiMode = true,
                    bestTimeSeconds = 35,
                    bestWpm = 55
                )
            )
        }

        enterSwedishMap(repo, oneStarLevel.id)
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + oneStarLevel.id).assertIsDisplayed()
        shot("090_fully_starred_scrolls_to_fewest_stars")

        // Scroll to the last level and verify the START bubble is still anchored on it.
        compose.onNodeWithTag(MAP_WORLD_PATH_LIST_TAG_PREFIX + Subject.SWEDISH.name)
            .performScrollToNode(hasTestTag(MAP_LEVEL_NODE_TAG_PREFIX + lastLevel.id))
        compose.waitForIdle()
        compose.onNodeWithTag(MAP_LEVEL_NODE_TAG_PREFIX + lastLevel.id).assertIsDisplayed()
        compose.onNodeWithText("START").assertIsDisplayed()
        shot("090_fully_starred_start_on_last")
    }
}
