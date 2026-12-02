package se.lixo.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.CourseBonusCurriculum
import se.lixo.app.domain.content.GeographyMapCurriculum
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.engine.MathProblemAttemptState
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathProblem
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.RewardSource
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType

class CourseBonusTest {

    private fun testRepo() = LixoRepository(
        lexiconCache = null,
        isDebugBuild = true,
        profileStore = null,
        content = BundledTestContent.repository()
    )

    @Test
    fun allCourses_generate10QuestionBonusTask() {
        val repo = testRepo()
        val courses = repo.courses.value
        val levels = repo.levels.value
        val tasks = repo.tasksById.value

        assertEquals(9, courses.size)
        val rng = Random(42)

        for (course in courses) {
            val (bonusLevel, bonusTask) = CourseBonusCurriculum.buildBonusLevelAndTask(course, levels, tasks, rng)
            assertTrue(CourseBonusCurriculum.isBonusLevelId(bonusLevel.id))
            assertEquals(course.id, bonusLevel.courseId)
            assertEquals(course.subject, bonusLevel.subject)

            when (course.subject) {
                Subject.GEOGRAPHY -> if (course.id == GeographyMapCurriculum.COURSE_ID) {
                    // Plan 079: the map course's "?" samples its own map questions, keeping their viewports.
                    assertEquals(TaskType.GEOGRAPHY_MAP, bonusTask.type)
                    assertTrue(bonusTask.flagQuestions.isEmpty())
                    assertEquals(10, bonusTask.mapQuestions.size)
                    assertEquals(10, bonusTask.mapQuestions.map { it.countryIso2 }.distinct().size)
                    val courseQuestions = levels.filter { it.courseId == course.id }
                        .flatMap { tasks.getValue(it.taskId).mapQuestions }
                    bonusTask.mapQuestions.forEach { q ->
                        assertTrue(courseQuestions.any { it.countryIso2 == q.countryIso2 && it.viewportId == q.viewportId })
                    }
                } else {
                    assertEquals(TaskType.GEOGRAPHY_FLAGS, bonusTask.type)
                    assertEquals(10, bonusTask.flagQuestions.size)
                    assertEquals(10, bonusTask.flagQuestions.map { it.countryIso2 }.distinct().size)
                }
                Subject.ENGLISH -> {
                    assertEquals(TaskType.ENGLISH_VOCAB, bonusTask.type)
                    assertEquals(10, bonusTask.englishItems.size)
                    assertEquals(10, bonusTask.englishItems.map { it.englishWord.lowercase() }.distinct().size)
                }
                Subject.MATH -> {
                    assertEquals(TaskType.MATH, bonusTask.type)
                    assertEquals(10, bonusTask.mathProblems.size)
                }
                Subject.SWEDISH -> {
                    assertEquals(TaskType.MATH, bonusTask.type)
                    assertEquals(10, bonusTask.mathProblems.size)
                    bonusTask.mathProblems.forEach { p ->
                        assertEquals(4, p.choices.size)
                        assertTrue(p.correctAnswer in p.choices)
                    }
                }
            }
        }
    }

    @Test
    fun geographyFinalMapBonus_staysPinnedToFlagCourse_notTheMapCourse() {
        val repo = testRepo()
        val levels = repo.levels.value

        assertEquals("bonus_course_geo_1", CourseBonusCurriculum.finalBonusLevelIdForSubject(Subject.GEOGRAPHY, levels))
        assertTrue(CourseBonusCurriculum.isFinalMapBonusLevel("bonus_course_geo_1", Subject.GEOGRAPHY, levels))
        // The map course's own "?" is a normal course bonus: no Legendary-ladder credit (plan 071).
        assertFalse(CourseBonusCurriculum.isFinalMapBonusLevel("bonus_course_geo_2", Subject.GEOGRAPHY, levels))
        // Other subjects still pick their highest-order course.
        assertEquals("bonus_course_sv_3", CourseBonusCurriculum.finalBonusLevelIdForSubject(Subject.SWEDISH, levels))
    }

    @Test
    fun isCourseCompleted_unlocksOnlyWhenFinalLevelHasAtLeastOneStar() {
        val repo = testRepo()
        val courses = repo.courses.value
        val levels = repo.levels.value
        val geoCourse = courses.first { it.subject == Subject.GEOGRAPHY }
        val finalLevel = CourseBonusCurriculum.finalLevelForCourse(geoCourse.id, levels)!!

        assertFalse(CourseBonusCurriculum.isCourseCompleted(geoCourse.id, levels, emptyMap()))

        val progress = mapOf(
            finalLevel.id to LevelProgress(
                profileId = "p1",
                levelId = finalLevel.id,
                levelOrder = finalLevel.order,
                starsEarned = 1,
                bestTimeSeconds = 40,
                bestWpm = 0,
                completedInAiMode = true
            )
        )
        assertTrue(CourseBonusCurriculum.isCourseCompleted(geoCourse.id, levels, progress))
    }

    @Test
    fun bonusRun_awardsRarityByStars_3Epic_2Rare_1Uncommon() {
        val repo = testRepo()
        val content = repo.content.active.value
        val courses = repo.courses.value
        val levels = repo.levels.value
        val tasks = repo.tasksById.value
        val geoCourse = courses.first { it.subject == Subject.GEOGRAPHY }
        val (bonusLevel, _) = CourseBonusCurriculum.buildBonusLevelAndTask(geoCourse, levels, tasks, Random(1))

        val engine = ProgressionAndGiftEngine(random = Random(123))
        val profile = ChildProfile(id = "p_bonus", displayName = "Saga", totalStars = 90)
        val today = DailyActivityRecord(profileId = profile.id, calendarDateIso = "2026-11-15")

        val expected = listOf(
            3 to Rarity.EPIC,
            2 to Rarity.RARE,
            1 to Rarity.UNCOMMON
        )
        for ((stars, expectedRarity) in expected) {
            val outcome = engine.recordLevelCompletion(
                profile = profile,
                level = bonusLevel,
                previousProgress = null,
                earnedStarsThisRun = stars,
                completedInAiMode = true,
                elapsedSeconds = 45,
                achievedWpm = 0,
                completedTimedChallenge = false,
                eligibleForRepetitionGift = true,
                clearedLevelsCountBeforeRun = 30,
                content = content,
                currentlyUnlockedItemIds = emptySet(),
                todayActivityBeforeRun = today,
                nowEpochMillis = 1000L
            )
            val bonusReward = outcome.newlyUnlockedRewards.singleOrNull { it.source == RewardSource.COURSE_BONUS }
            assertTrue(bonusReward != null, "Expected COURSE_BONUS reward for $stars stars")
            assertEquals(expectedRarity, bonusReward.item.rarity, "Wrong rarity for $stars stars")
        }
    }

    @Test
    fun bonusStars_followFirstTryAccuracy_allEpic_eightRare_sevenUncommon() {
        val total = CourseBonusCurriculum.QUESTION_COUNT
        fun states(firstTry: Int) = List(total) { i ->
            val p = MathProblem(
                id = "q$i",
                type = MathProblemType.ADDITION,
                promptSv = "1 + $i = ?",
                correctAnswer = "${1 + i}",
                choices = listOf("${1 + i}", "0"),
                hintStep1Sv = "h1",
                hintStep2Sv = "h2"
            )
            MathProblemAttemptState(p, wrongAttempts = if (i < firstTry) 0 else 1, isSolved = true)
        }
        fun bonusStars(firstTry: Int, elapsed: Int): Int {
            val s = MathEngine().evaluateMathSession(
                states(firstTry),
                elapsed,
                CourseBonusCurriculum.BONUS_TIME_SECONDS,
                isTimedChallenge = true
            )
            return CourseBonusCurriculum.starsForMathRun("bonus_course_math_1", s.starsEarned, s.firstTryCorrectCount, s.totalProblems)
        }

        val slow = CourseBonusCurriculum.BONUS_TIME_SECONDS + 1
        assertEquals(3, bonusStars(10, slow))
        assertEquals(2, bonusStars(8, 10))
        assertEquals(1, bonusStars(7, 10))
        assertEquals(Rarity.EPIC, CourseBonusCurriculum.rewardRarityForStars(bonusStars(10, slow)))
        assertEquals(Rarity.RARE, CourseBonusCurriculum.rewardRarityForStars(bonusStars(8, 10)))
        assertEquals(Rarity.UNCOMMON, CourseBonusCurriculum.rewardRarityForStars(bonusStars(7, 10)))

        // A regular (non-bonus) level keeps the engine's stars: all first try but slow is 2, not 3.
        val s = MathEngine().evaluateMathSession(states(10), slow, CourseBonusCurriculum.BONUS_TIME_SECONDS, true)
        assertEquals(2, CourseBonusCurriculum.starsForMathRun("level_2", s.starsEarned, s.firstTryCorrectCount, s.totalProblems))
    }

    @Test
    fun englishBonusTask_samplesFrom100AdvancedEverydayWords_neverEarlyLevels() {
        val repo = testRepo()
        val enCourse = repo.courses.value.first { it.subject == Subject.ENGLISH }
        val levels = repo.levels.value
        val tasks = repo.tasksById.value

        val earlyWords = se.lixo.app.domain.content.EnglishCurriculum.LEVELS
            .filter { it.order <= 50 }
            .flatMap { it.items }
            .map { it.englishWord.lowercase() }
            .toSet()
        val advancedWords = se.lixo.app.domain.content.EnglishCurriculum.ADVANCED_EVERYDAY_ITEMS
            .map { it.englishWord.lowercase() }
            .toSet()
        assertEquals(100, advancedWords.size)

        for (seed in 1..20) {
            val (_, bonusTask) = CourseBonusCurriculum.buildBonusLevelAndTask(enCourse, levels, tasks, Random(seed))
            assertEquals(10, bonusTask.englishItems.size)
            val pickedWords = bonusTask.englishItems.map { it.englishWord.lowercase() }
            assertEquals(10, pickedWords.distinct().size)
            for (w in pickedWords) {
                assertFalse(w in earlyWords, "Bonus English task must not contain early word '$w'")
                assertTrue(w in advancedWords, "Bonus English task word '$w' must come from the 100 advanced everyday words")
            }
        }
    }
}
