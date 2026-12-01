package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.LevelCompletionOutcome
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.RewardSource
import se.lixo.app.domain.model.Subject
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.ui.components.celebration.CelebrationSequenceHost
import se.lixo.app.ui.components.celebration.CelebrationStep
import se.lixo.app.ui.components.celebration.REWARD_CHEST_TAG
import se.lixo.app.ui.components.celebration.buildCelebrationSteps
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Plan 078: finishing the level that completes 3-star mastery of a subject map shows a 10-chest
 * celebration queue (one chest per mythic set piece) with "MYTISK" rarity badges and the
 * "<map>-mästerskapet (n/10)" labels, through the real engine and [CelebrationSequenceHost].
 *
 * The engine runs against the real bundled pack and the real seeded campaign: English (the
 * smallest map, 20 levels) is fully 3-starred except its last level, which this run clears.
 */
class MapMasteryCelebrationTest {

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

    /** The real engine's outcome for 3-starring the last English level with every other one already 3-starred. */
    private fun masteryOutcome(): LevelCompletionOutcome {
        val content = TestContent.active
        val (levels, _) = LixoRepository.buildSeedCampaignLevelsAndTasks(content.dropRules.levelRewards)
        val english = levels.filter { it.subject == Subject.ENGLISH }.sortedBy { it.order }
        val last = english.last()
        val profileId = "p_mastery078"
        val progress = english.dropLast(1).associate {
            it.id to LevelProgress(
                profileId = profileId,
                levelId = it.id,
                levelOrder = it.order,
                starsEarned = 3,
                completedInAiMode = true,
                bestTimeSeconds = 30,
                bestWpm = 0
            )
        }
        val outcome = ProgressionAndGiftEngine().recordLevelCompletion(
            profile = ChildProfile(id = profileId, displayName = "Saga", totalStars = 40),
            level = last,
            previousProgress = null,
            earnedStarsThisRun = 3,
            completedInAiMode = true,
            elapsedSeconds = 30,
            achievedWpm = 0,
            completedTimedChallenge = false,
            eligibleForRepetitionGift = true,
            clearedLevelsCountBeforeRun = progress.size,
            content = content,
            currentlyUnlockedItemIds = emptySet(),
            todayActivityBeforeRun = DailyActivityRecord(profileId = profileId, calendarDateIso = "2026-12-01"),
            nowEpochMillis = 1L,
            levels = levels,
            progressByLevelId = progress
        )
        // Keep only the mastery batch, so the queue under test is exactly the 10 mythic chests
        // (the run's other, randomly-rolled rewards are covered by the host tests).
        return outcome.copy(
            newlyUnlockedRewards = outcome.newlyUnlockedRewards.filter { it.source == RewardSource.MAP_MASTERY },
            newlyUnlockedAvatarIds = emptyList(),
            nextChallengeByRewardItemId = emptyMap(),
            ownedRewardNextChallenges = emptyList(),
            chestOutcome = null,
            giftOutcome = null
        )
    }

    @Test
    fun masteringTheEnglishMap_celebratesTenMythicChestsWithBadgesAndLabels() {
        val content = TestContent.active
        val outcome = masteryOutcome()

        val chestSteps = buildCelebrationSteps(outcome).filterIsInstance<CelebrationStep.Chest>()
        assertEquals("one chest per set piece", 10, chestSteps.size)
        assertTrue(chestSteps.all { it.source == RewardSource.MAP_MASTERY && it.item.rarity == Rarity.MYTHIC })
        assertEquals(
            content.dropRules.masterySetItemIds.getValue(Subject.ENGLISH),
            chestSteps.map { it.item.id }
        )

        var finished = false
        compose.setContent {
            LixoTheme {
                CelebrationSequenceHost(
                    content = content,
                    outcome = outcome,
                    starsEarned = 3,
                    onEquipItem = {},
                    onSelectAvatar = {},
                    onFinished = { finished = true }
                )
            }
        }

        for ((index, step) in chestSteps.withIndex()) {
            val label = "Engelskavärlden-mästerskapet (${index + 1}/10)"
            assertEquals(label, step.labelDetailSv)
            compose.waitUntil(20_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(LixoStrings.CHEST_TAP_TO_OPEN).assertExists()
            if (index == 0) shot("078_mastery_chest_closed")

            compose.onNodeWithTag(REWARD_CHEST_TAG).performClick()
            val badge = "${LixoStrings.rarityName(Rarity.MYTHIC).uppercase()} · ${LixoStrings.slotName(step.item.slot)}"
            compose.waitUntil(10_000) { compose.onAllNodesWithText(badge).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(content.itemName(step.item)).assertExists()
            if (index == 0) shot("078_mastery_chest_opened")

            // The chest auto-finishes, then the "equip now?" dialog follows; close it for the next chest.
            compose.waitUntil(10_000) { compose.onAllNodesWithText(LixoStrings.SHEET_CLOSE_BTN).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(LixoStrings.SHEET_CLOSE_BTN).performClick()
        }

        compose.waitUntil(10_000) { finished }
        assertTrue(compose.onAllNodesWithTag(REWARD_CHEST_TAG).fetchSemanticsNodes().isEmpty())
    }
}
