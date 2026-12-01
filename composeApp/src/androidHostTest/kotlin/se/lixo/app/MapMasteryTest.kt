package se.lixo.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.ActiveContent
import se.lixo.app.domain.content.CourseBonusCurriculum
import se.lixo.app.domain.engine.LevelCompletionOutcome
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.RewardSource
import se.lixo.app.domain.model.Subject

/** Plan 078: mythic map-mastery sets (3 stars on every real level of a subject map). */
class MapMasteryTest {

    private val content: ActiveContent = BundledTestContent.content

    private val levels: List<CampaignLevel> by lazy {
        LixoRepository(
            lexiconCache = null,
            isDebugBuild = true,
            profileStore = null,
            content = BundledTestContent.repository()
        ).levels.value
    }

    private fun progress(level: CampaignLevel, stars: Int) = LevelProgress(
        profileId = PROFILE_ID,
        levelId = level.id,
        levelOrder = level.order,
        starsEarned = stars,
        completedInAiMode = true,
        bestTimeSeconds = 30,
        bestWpm = 0
    )

    private fun subjectLevels(subject: Subject) = levels.filter { it.subject == subject }.sortedBy { it.order }

    /** Every level of [subject] at 3 stars except [skip] (absent from the map). */
    private fun masteredExcept(subject: Subject, skip: CampaignLevel? = null): Map<String, LevelProgress> =
        subjectLevels(subject).filter { it.id != skip?.id }.associate { it.id to progress(it, 3) }

    private fun finish(
        level: CampaignLevel,
        progressBefore: Map<String, LevelProgress>,
        owned: Set<String> = emptySet(),
        stars: Int = 3,
        passLevels: Boolean = true
    ): LevelCompletionOutcome = ProgressionAndGiftEngine(random = Random(42)).recordLevelCompletion(
        profile = ChildProfile(id = PROFILE_ID, displayName = "Saga", totalStars = 90),
        level = level,
        previousProgress = progressBefore[level.id],
        earnedStarsThisRun = stars,
        completedInAiMode = true,
        elapsedSeconds = 30,
        achievedWpm = 0,
        completedTimedChallenge = false,
        eligibleForRepetitionGift = true,
        clearedLevelsCountBeforeRun = progressBefore.size,
        content = content,
        currentlyUnlockedItemIds = owned,
        todayActivityBeforeRun = DailyActivityRecord(profileId = PROFILE_ID, calendarDateIso = "2026-12-01"),
        nowEpochMillis = 1000L,
        levels = if (passLevels) levels else emptyList(),
        progressByLevelId = progressBefore
    )

    private fun LevelCompletionOutcome.mastery() = newlyUnlockedRewards.filter { it.source == RewardSource.MAP_MASTERY }

    // --- CourseBonusCurriculum.isSubjectFullyMastered ---

    @Test
    fun isSubjectFullyMastered_trueOnlyWhenEveryRealLevelHasThreeStars() {
        for (subject in Subject.entries) {
            val all = masteredExcept(subject)
            assertTrue(CourseBonusCurriculum.isSubjectFullyMastered(subject, levels, all), "$subject all 3-star")
            assertFalse(CourseBonusCurriculum.isSubjectFullyMastered(subject, levels, emptyMap()), "$subject empty")

            val last = subjectLevels(subject).last()
            assertFalse(
                CourseBonusCurriculum.isSubjectFullyMastered(subject, levels, masteredExcept(subject, skip = last)),
                "$subject missing progress on one level"
            )
            assertFalse(
                CourseBonusCurriculum.isSubjectFullyMastered(subject, levels, all + (last.id to progress(last, 2))),
                "$subject one level at 2 stars"
            )
        }
    }

    @Test
    fun isSubjectFullyMastered_ignoresBonusLevelsAndOtherSubjects() {
        val subject = Subject.ENGLISH
        val all = masteredExcept(subject)
        val course = subjectLevels(subject).first().courseId
        val bonusId = CourseBonusCurriculum.bonusLevelId(course)
        val bonusLevel = subjectLevels(subject).first().copy(id = bonusId)

        // A "?" bonus level in the list (even unplayed) does not block mastery...
        assertTrue(CourseBonusCurriculum.isSubjectFullyMastered(subject, levels + bonusLevel, all))
        // ...and neither does a 1-star bonus entry in the progress map.
        assertTrue(
            CourseBonusCurriculum.isSubjectFullyMastered(subject, levels, all + (bonusId to progress(bonusLevel, 1)))
        )
        // Other subjects' progress never counts.
        assertFalse(CourseBonusCurriculum.isSubjectFullyMastered(Subject.MATH, levels, all))
        // No levels for the subject at all is never "mastered".
        assertFalse(CourseBonusCurriculum.isSubjectFullyMastered(subject, emptyList(), all))
    }

    @Test
    fun subjectLevelCounts_matchPlan() {
        val real = levels.filter { !CourseBonusCurriculum.isBonusLevelId(it.id) }.groupBy { it.subject }
        assertEquals(40, real.getValue(Subject.SWEDISH).size)
        assertEquals(100, real.getValue(Subject.MATH).size)
        assertEquals(20, real.getValue(Subject.ENGLISH).size)
        // 30 flag levels (plan 037) + 30 map levels (plan 079): mastery needs all 60 at 3 stars.
        assertEquals(60, real.getValue(Subject.GEOGRAPHY).size)
    }

    // --- Engine award ---

    @Test
    fun finishingLastLevel_awardsExactlyTheSubjectsTenUnownedMasteryItems() {
        for (subject in Subject.entries) {
            val last = subjectLevels(subject).last()
            val outcome = finish(last, masteredExcept(subject, skip = last))

            val mastery = outcome.mastery()
            val expectedIds = content.dropRules.masterySetItemIds.getValue(subject)
            assertEquals(10, mastery.size, "$subject")
            assertEquals(expectedIds, mastery.map { it.item.id }, "$subject awards in set order")
            assertTrue(mastery.all { it.item.rarity == Rarity.MYTHIC })
            assertEquals(
                (1..10).map { "${se.lixo.app.domain.model.AchievementStrings.mapNameSv(subject)}-mästerskapet ($it/10)" },
                mastery.map { it.labelDetailSv }
            )
            // Mastery rewards come after the run's other rewards, and nothing else is MYTHIC.
            assertEquals(10, outcome.newlyUnlockedRewards.count { it.item.rarity == Rarity.MYTHIC })
            assertEquals(
                outcome.newlyUnlockedRewards.size - 10,
                outcome.newlyUnlockedRewards.indexOfFirst { it.source == RewardSource.MAP_MASTERY },
                "MAP_MASTERY batch is last"
            )
        }
    }

    @Test
    fun firstClearAtThreeStarsAwardsTheSet_andUpgradeFromTwoStarsToo() {
        val subject = Subject.ENGLISH
        val last = subjectLevels(subject).last()
        val others = masteredExcept(subject, skip = last)

        assertEquals(10, finish(last, others, stars = 3).mastery().size, "first clear at 3 stars")
        assertEquals(10, finish(last, others + (last.id to progress(last, 2)), stars = 3).mastery().size, "2 -> 3 stars")
    }

    @Test
    fun notAwardedWhileAnyLevelIsBelowThreeStars_orForAnotherSubject() {
        val subject = Subject.ENGLISH
        val levelsOfSubject = subjectLevels(subject)
        val last = levelsOfSubject.last()
        val first = levelsOfSubject.first()

        // The last level is cleared with 3 stars but the first one only has 2.
        val withWeakFirst = masteredExcept(subject, skip = last) + (first.id to progress(first, 2))
        assertTrue(finish(last, withWeakFirst).mastery().isEmpty())

        // Clearing the last level with only 2 stars is not mastery either.
        assertTrue(finish(last, masteredExcept(subject, skip = last), stars = 2).mastery().isEmpty())

        // Finishing an unrelated level never awards another subject's set.
        val math = subjectLevels(Subject.MATH).first()
        assertTrue(finish(math, masteredExcept(subject)).mastery().isEmpty())
    }

    @Test
    fun replayAfterFullAward_awardsNothing_andRecoveryCompletesAPartialSet() {
        val subject = Subject.ENGLISH
        val last = subjectLevels(subject).last()
        val everything = masteredExcept(subject)
        val setIds = content.dropRules.masterySetItemIds.getValue(subject)

        // Replaying the maxed last level with the whole set owned: nothing to award.
        val replay = finish(last, everything, owned = setIds.toSet())
        assertTrue(replay.mastery().isEmpty(), "idempotent once owned")

        // Recovery: 4 pieces owned (e.g. an interrupted award) -> only the other 6, at their set positions.
        val owned = setIds.take(4).toSet()
        val recovery = finish(last, everything, owned = owned).mastery()
        assertEquals(setIds.drop(4), recovery.map { it.item.id })
        assertEquals("Engelskavärlden-mästerskapet (5/10)", recovery.first().labelDetailSv)
        assertEquals("Engelskavärlden-mästerskapet (10/10)", recovery.last().labelDetailSv)
    }

    @Test
    fun withoutLevels_orWithoutAMasterySetInThePack_nothingIsAwarded() {
        val subject = Subject.ENGLISH
        val last = subjectLevels(subject).last()
        val others = masteredExcept(subject, skip = last)
        assertTrue(finish(last, others, passLevels = false).mastery().isEmpty(), "default args disable mastery")

        val noSets = ActiveContent.from(
            content.pack.copy(dropRules = content.dropRules.copy(masterySetItemIds = emptyMap()))
        )
        val outcome = ProgressionAndGiftEngine(random = Random(42)).recordLevelCompletion(
            profile = ChildProfile(id = PROFILE_ID, displayName = "Saga", totalStars = 90),
            level = last,
            previousProgress = null,
            earnedStarsThisRun = 3,
            completedInAiMode = true,
            elapsedSeconds = 30,
            achievedWpm = 0,
            completedTimedChallenge = false,
            eligibleForRepetitionGift = true,
            clearedLevelsCountBeforeRun = others.size,
            content = noSets,
            currentlyUnlockedItemIds = emptySet(),
            todayActivityBeforeRun = DailyActivityRecord(profileId = PROFILE_ID, calendarDateIso = "2026-12-01"),
            nowEpochMillis = 1000L,
            levels = levels,
            progressByLevelId = others
        )
        assertTrue(outcome.mastery().isEmpty())
    }

    // --- Never rolled ---

    @Test
    fun masteryItemsNeverAppearInChestGiftOrOnboardingRolls() {
        val masteryIds = content.dropRules.masterySetItemIds.values.flatten().toSet()
        assertEquals(40, masteryIds.size)
        val engine = ProgressionAndGiftEngine(random = Random(7))
        val rules = content.dropRules
        repeat(1500) {
            assertTrue(engine.rollChest(content.items, emptySet(), rules)!!.rolledItem.id !in masteryIds)
            assertTrue(engine.rollPresentGift(Subject.ENGLISH, content.items, emptySet(), rules).rolledItem.id !in masteryIds)
        }
        val owned = mutableSetOf<String>()
        repeat(60) {
            val item = engine.rollOnboardingItem(content, owned) ?: return@repeat
            assertTrue(item.id !in masteryIds)
            owned += item.id
        }
        assertTrue(
            content.items.filter { it.id in masteryIds }.none { ProgressionAndGiftEngine.isChestEligible(it) }
        )
    }
}

private const val PROFILE_ID = "p_mastery"
