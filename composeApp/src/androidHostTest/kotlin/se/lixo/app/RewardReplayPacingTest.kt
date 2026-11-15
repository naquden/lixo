package se.lixo.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.RewardSource
import se.lixo.app.domain.model.Subject

class RewardReplayPacingTest {

    @Test
    fun replay_doesNotAwardChestUntilFlitkistaFills() {
        val content = BundledTestContent.content
        val (levels, _) = LixoRepository.buildSeedCampaignLevelsAndTasks(content.dropRules.levelRewards)
        val mathLevel = levels.first { it.subject == Subject.MATH }
        val engine = ProgressionAndGiftEngine(random = Random(42))

        var profile = ChildProfile(
            id = "p_replay",
            displayName = "Saga",
            totalStars = 3,
            chestProgressHalfPoints = 0
        )
        val prevProgress = LevelProgress(
            profileId = profile.id,
            levelId = mathLevel.id,
            levelOrder = mathLevel.order,
            starsEarned = 3,
            bestTimeSeconds = 20,
            bestWpm = 0,
            completedInAiMode = true
        )
        val today = DailyActivityRecord(profileId = profile.id, calendarDateIso = "2026-11-15")

        // Replay the same level 10 times: 0 chests awarded until Flitkista fills (at 20 half-points).
        repeat(10) { attempt ->
            val outcome = engine.recordLevelCompletion(
                profile = profile,
                level = mathLevel,
                previousProgress = prevProgress,
                earnedStarsThisRun = 3,
                completedInAiMode = true,
                elapsedSeconds = 20,
                achievedWpm = 0,
                completedTimedChallenge = false,
                eligibleForRepetitionGift = true,
                clearedLevelsCountBeforeRun = 1,
                content = content,
                currentlyUnlockedItemIds = emptySet(),
                todayActivityBeforeRun = today,
                nowEpochMillis = 1000L + attempt
            )
            assertTrue(
                outcome.newlyUnlockedRewards.isEmpty(),
                "Replay #$attempt should not award a chest, got ${outcome.newlyUnlockedRewards}"
            )
            profile = outcome.updatedProfile
        }
        assertEquals(10, profile.chestProgressHalfPoints)
    }

    @Test
    fun zeroNewStarReplay_doesNotDrainDeferredStarUnlocks() {
        val content = BundledTestContent.content
        val firstStarThreshold = content.dropRules.starUnlocks.minOf { it.stars }
        assertTrue(firstStarThreshold >= 25, "First star unlock should be >= 25, was $firstStarThreshold")

        val (levels, _) = LixoRepository.buildSeedCampaignLevelsAndTasks(content.dropRules.levelRewards)
        val mathLevel = levels.first { it.subject == Subject.MATH }
        val engine = ProgressionAndGiftEngine(random = Random(7))

        val profile = ChildProfile(
            id = "p_star_gate",
            displayName = "Saga",
            totalStars = firstStarThreshold,
            chestProgressHalfPoints = 0
        )
        val prevProgress = LevelProgress(
            profileId = profile.id,
            levelId = mathLevel.id,
            levelOrder = mathLevel.order,
            starsEarned = 3,
            bestTimeSeconds = 20,
            bestWpm = 0,
            completedInAiMode = true
        )
        val today = DailyActivityRecord(profileId = profile.id, calendarDateIso = "2026-11-15")

        val outcome = engine.recordLevelCompletion(
            profile = profile,
            level = mathLevel,
            previousProgress = prevProgress,
            earnedStarsThisRun = 3,
            completedInAiMode = true,
            elapsedSeconds = 20,
            achievedWpm = 0,
            completedTimedChallenge = false,
            eligibleForRepetitionGift = true,
            clearedLevelsCountBeforeRun = 10,
            content = content,
            currentlyUnlockedItemIds = emptySet(),
            todayActivityBeforeRun = today,
            nowEpochMillis = 1000L
        )
        assertTrue(
            outcome.newlyUnlockedRewards.none { it.source == RewardSource.STARS },
            "0-new-star replay must not drain star unlocks"
        )
    }

    @Test
    fun firstClears_doNotAwardChestOnEveryLevel_level7And9AreEmpty() {
        val content = BundledTestContent.content
        val (levels, _) = LixoRepository.buildSeedCampaignLevelsAndTasks(content.dropRules.levelRewards)
        val mathLevels = levels.filter { it.subject == Subject.MATH }.take(10)
        val engine = ProgressionAndGiftEngine(random = Random(99))

        var profile = ChildProfile(id = "p_cadence", displayName = "Saga", totalStars = 0)
        val unlocked = mutableSetOf<String>()
        val today = DailyActivityRecord(profileId = profile.id, calendarDateIso = "2026-11-15")

        val chestOnClearNumber = mutableListOf<Int>()
        mathLevels.forEachIndexed { idx, level ->
            val clearNum = idx + 1
            val outcome = engine.recordLevelCompletion(
                profile = profile,
                level = level,
                previousProgress = null,
                earnedStarsThisRun = 3,
                completedInAiMode = true,
                elapsedSeconds = 20,
                achievedWpm = 0,
                completedTimedChallenge = false,
                eligibleForRepetitionGift = true,
                clearedLevelsCountBeforeRun = idx,
                content = content,
                currentlyUnlockedItemIds = unlocked,
                todayActivityBeforeRun = today,
                nowEpochMillis = 1000L + idx
            )
            if (outcome.newlyUnlockedRewards.isNotEmpty()) {
                chestOnClearNumber += clearNum
            }
            unlocked += outcome.newlyUnlockedRewards.map { it.item.id }
            profile = outcome.updatedProfile
        }

        // Onboarding levels in 1..10 are [1, 2, 3, 4, 5, 6, 8, 10]; clears 7 and 9 must NOT award chests.
        assertTrue(7 !in chestOnClearNumber, "Clear #7 should not award a chest, got $chestOnClearNumber")
        assertTrue(9 !in chestOnClearNumber, "Clear #9 should not award a chest, got $chestOnClearNumber")
    }
}
