package se.lixo.app.parent

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.parent.MilestoneKind
import se.lixo.app.domain.parent.ParentProgressCalculator
import se.lixo.app.domain.parent.ParentProgressInsights
import se.lixo.app.domain.parent.PracticeCategory
import se.lixo.app.ui.theme.LixoStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** doc/plans/087: the pure aggregation behind the parent progress view. */
class ParentProgressCalculatorTest {

    private val today = LocalDate(2026, 12, 6) // a Sunday, its week starts Monday 2026-11-30
    private val tz = TimeZone.UTC
    private val profile = ChildProfile(id = "p", displayName = "Ella", tutorialCompleted = true)

    private fun millis(date: LocalDate): Long = date.atStartOfDayIn(tz).toEpochMilliseconds()

    private fun day(date: LocalDate, block: (DailyActivityRecord) -> DailyActivityRecord = { it }) =
        block(DailyActivityRecord("p", date.toString()))

    private fun activeDay(date: LocalDate) = day(date) { it.copy(readingTasksCompleted = 1) }

    private fun build(
        profile: ChildProfile = this.profile,
        daily: List<DailyActivityRecord> = emptyList(),
        words: List<StruggledWordLog> = emptyList(),
        mistakes: List<MathErrorLog> = emptyList(),
        levels: List<CampaignLevel> = emptyList(),
        progress: Map<String, LevelProgress> = emptyMap()
    ): ParentProgressInsights = ParentProgressCalculator.build(
        profile = profile,
        dailyActivity = daily,
        struggledWords = words,
        mistakes = mistakes,
        levels = levels,
        levelProgress = progress,
        today = today,
        timeZone = tz
    )

    private fun mistake(
        id: String,
        type: MathProblemType,
        prompt: String,
        subject: Subject,
        ts: Long = 1L,
        wrong: Int = 1,
        hints: Int = 0,
        mastered: Long? = null
    ) = MathErrorLog(id, "p", type, prompt, wrong, hints, ts, subject, mastered)

    private fun summary(insights: ParentProgressInsights, subject: Subject) =
        insights.subjects.first { it.subject == subject }

    @Test
    fun mistakes_areSeparatedBySubject() {
        val insights = build(
            mistakes = listOf(
                mistake("1", MathProblemType.ADDITION, "Vad blir 5 + 7?", Subject.MATH),
                mistake("2", MathProblemType.FLAG, "Vilken flagga har Peru?", Subject.GEOGRAPHY),
                mistake("3", MathProblemType.MAP, "Klicka på Peru på kartan!", Subject.GEOGRAPHY),
                mistake("4", MathProblemType.WORD_PROBLEM, "Vad betyder ordet \"dog\"?\n(I have a dog.)", Subject.ENGLISH),
                mistake("5", MathProblemType.WORD_PROBLEM, "Vilket ord saknas?\n\"k_tten\"", Subject.SWEDISH)
            )
        )
        assertEquals(4, insights.subjects.size)
        assertEquals(Subject.entries, insights.subjects.map { it.subject })
        assertEquals(listOf("Vad blir 5 + 7?"), summary(insights, Subject.MATH).openPractice.map { it.title })
        assertEquals(
            setOf(PracticeCategory.FLAG, PracticeCategory.MAP),
            summary(insights, Subject.GEOGRAPHY).openPractice.map { it.category }.toSet()
        )
        assertEquals(
            listOf(PracticeCategory.ENGLISH_WORD),
            summary(insights, Subject.ENGLISH).openPractice.map { it.category }
        )
        assertEquals(
            listOf(PracticeCategory.SWEDISH_CLOZE),
            summary(insights, Subject.SWEDISH).openPractice.map { it.category }
        )
    }

    @Test
    fun mistakes_groupedByPrompt() {
        val prompt = "Vad betyder ordet \"dog\"?\n(I have a dog.)"
        val insights = build(
            mistakes = listOf(
                mistake("1", MathProblemType.WORD_PROBLEM, prompt, Subject.ENGLISH, ts = 10L, wrong = 1, hints = 0),
                mistake("2", MathProblemType.WORD_PROBLEM, prompt, Subject.ENGLISH, ts = 30L, wrong = 2, hints = 1),
                mistake("3", MathProblemType.WORD_PROBLEM, prompt, Subject.ENGLISH, ts = 20L, wrong = 1, hints = 2)
            )
        )
        val item = summary(insights, Subject.ENGLISH).openPractice.single()
        assertEquals(3, item.occurrences)
        assertEquals(4, item.wrongAttempts)
        assertEquals(3, item.hintsUsed)
        assertEquals(30L, item.lastSeenEpochMillis)
        assertEquals("Vad betyder ordet \"dog\"?", item.title)
        assertEquals("(I have a dog.)", item.detail)
    }

    @Test
    fun mastery_requiresAllRowsMastered() {
        val prompt = "Vad blir 5 + 7?"
        val allMastered = build(
            mistakes = listOf(
                mistake("1", MathProblemType.ADDITION, prompt, Subject.MATH, mastered = 100L),
                mistake("2", MathProblemType.ADDITION, prompt, Subject.MATH, mastered = 300L)
            )
        )
        val math = summary(allMastered, Subject.MATH)
        assertTrue(math.openPractice.isEmpty())
        assertEquals(300L, math.masteredPractice.single().masteredAtEpochMillis)

        val partly = build(
            mistakes = listOf(
                mistake("1", MathProblemType.ADDITION, prompt, Subject.MATH, mastered = 100L),
                mistake("2", MathProblemType.ADDITION, prompt, Subject.MATH, mastered = null)
            )
        )
        val partlyMath = summary(partly, Subject.MATH)
        assertEquals(1, partlyMath.openPractice.size)
        assertTrue(partlyMath.masteredPractice.isEmpty())
    }

    @Test
    fun weeks_areMondayAligned_andWindowed() {
        val insights = build(
            daily = listOf(
                activeDay(LocalDate(2026, 12, 6)), // Sunday of the current week
                activeDay(LocalDate(2026, 11, 30)), // Monday of the current week
                activeDay(LocalDate(2026, 11, 25)), // previous week
                activeDay(today.plus(-70, DateTimeUnit.DAY)) // 10 weeks ago: outside the window
            )
        )
        assertEquals(8, insights.weeks.size)
        val last = insights.weeks.last()
        assertEquals(LocalDate(2026, 11, 30), last.weekStart)
        assertEquals(2, last.activeDays)
        assertEquals(1, insights.weeks[6].activeDays)
        assertEquals(LocalDate(2026, 10, 12), insights.weeks.first().weekStart)
        assertEquals(3, insights.weeks.sumOf { it.activeDays })
        assertEquals(4, insights.totalActiveDays)
    }

    @Test
    fun milestones_cumulativeThresholdsOncePerKind() {
        val a = LocalDate(2026, 10, 1)
        val b = LocalDate(2026, 10, 20)
        val insights = build(
            daily = listOf(
                day(a) { it.copy(readingTasksCompleted = 1) },
                day(b) { it.copy(readingTasksCompleted = 9) }
            )
        )
        val reading = insights.milestones.filter { it.kind == MilestoneKind.READING_TASKS }
        assertEquals(2, reading.size)
        assertEquals(a, reading.first { it.value == 1 }.date)
        assertEquals(b, reading.first { it.value == 10 }.date)
        assertEquals(reading.size, reading.distinctBy { it.value }.size)
    }

    @Test
    fun milestones_streakResetsOnGap() {
        val start = LocalDate(2026, 9, 1)
        val firstRun = (0 until 3).map { start.plus(it, DateTimeUnit.DAY) }
        val secondStart = start.plus(10, DateTimeUnit.DAY)
        val secondRun = (0 until 7).map { secondStart.plus(it, DateTimeUnit.DAY) }
        val insights = build(daily = (firstRun + secondRun).map(::activeDay))
        val streaks = insights.milestones.filter { it.kind == MilestoneKind.STREAK }
        assertEquals(firstRun.last(), streaks.single { it.value == 3 }.date)
        assertEquals(secondRun.last(), streaks.single { it.value == 7 }.date)
        assertEquals(2, streaks.size)
    }

    @Test
    fun milestones_startedAndMastered() {
        val created = LocalDate(2026, 10, 5)
        val mastered = LocalDate(2026, 11, 2)
        val later = LocalDate(2026, 11, 9)
        val insights = build(
            profile = profile.copy(createdAtEpochMillis = millis(created)),
            words = listOf(
                StruggledWordLog("w2", "p", "korallrev", "ko-rall-rev", "l", 2, 5L, masteredAtEpochMillis = millis(later)),
                StruggledWordLog("w1", "p", "djungel", "djung-el", "l", 1, 5L, masteredAtEpochMillis = millis(mastered))
            )
        )
        val started = insights.milestones.single { it.kind == MilestoneKind.STARTED }
        assertEquals(created, started.date)
        val first = insights.milestones.single { it.kind == MilestoneKind.WORDS_MASTERED && it.value == 1 }
        assertEquals(mastered, first.date)
        assertEquals(insights.milestones.sortedByDescending { it.date }.map { it.date }, insights.milestones.map { it.date })
        assertEquals(MilestoneKind.STARTED, insights.milestones.last().kind)
    }

    @Test
    fun growth_wpmNeedsTwoWeeks() {
        val oneWeek = build(
            daily = listOf(day(LocalDate(2026, 11, 2)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 56, readingWpmRuns = 2) })
        )
        assertNull(oneWeek.growth.firstWpm)
        assertNull(oneWeek.growth.recentWpm)

        val sameWeekTwice = build(
            daily = listOf(
                day(LocalDate(2026, 11, 2)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 28, readingWpmRuns = 1) },
                day(LocalDate(2026, 11, 3)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 30, readingWpmRuns = 1) }
            )
        )
        assertNull(sameWeekTwice.growth.firstWpm)

        val threeWeeks = build(
            daily = listOf(
                day(LocalDate(2026, 11, 2)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 56, readingWpmRuns = 2) }, // 28
                day(LocalDate(2026, 11, 23)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 80, readingWpmRuns = 2) }, // 40
                day(LocalDate(2026, 12, 1)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 84, readingWpmRuns = 2) } // 42
            )
        )
        assertEquals(28, threeWeeks.growth.firstWpm)
        assertEquals(41, threeWeeks.growth.recentWpm) // (80 + 84) / 4

        val twoWeeks = build(
            daily = listOf(
                day(LocalDate(2026, 11, 2)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 56, readingWpmRuns = 2) },
                day(LocalDate(2026, 12, 1)) { it.copy(readingTasksCompleted = 1, readingWpmSum = 84, readingWpmRuns = 2) }
            )
        )
        assertEquals(28, twoWeeks.growth.firstWpm)
        assertEquals(42, twoWeeks.growth.recentWpm)
    }

    private fun level(id: String, order: Int, subject: Subject) = CampaignLevel(
        id = id,
        courseId = "course_${subject.id}",
        order = order,
        title = id,
        biomeNameSv = "Skog",
        subject = subject,
        difficulty = 1,
        timeRequirementSeconds = 30,
        referenceWpm = 40,
        taskId = "task_$id"
    )

    private fun progress(levelId: String, stars: Int, wpm: Int = 0) =
        LevelProgress("p", levelId, 1, stars, true, 30, wpm)

    @Test
    fun levels_excludeBonusAndCountStars() {
        val levels = listOf(
            level("sv_1", 1, Subject.SWEDISH),
            level("sv_2", 2, Subject.SWEDISH),
            level("bonus_course_swedish", 3, Subject.SWEDISH),
            level("m_1", 4, Subject.MATH),
            level("f_1", 5, Subject.GEOGRAPHY)
        )
        val insights = build(
            levels = levels,
            progress = mapOf(
                "sv_1" to progress("sv_1", 3, wpm = 44),
                "sv_2" to progress("sv_2", 0),
                "bonus_course_swedish" to progress("bonus_course_swedish", 3),
                "m_1" to progress("m_1", 2),
                "f_1" to progress("f_1", 1)
            )
        )
        val swedish = summary(insights, Subject.SWEDISH)
        assertEquals(1, swedish.levelsCleared)
        assertEquals(2, swedish.levelsTotal)
        assertEquals(1, swedish.threeStarLevels)
        assertEquals(3, swedish.starsEarned)
        assertEquals(44, swedish.bestWpm)
        assertEquals(1, summary(insights, Subject.MATH).levelsCleared)
        assertEquals(0, summary(insights, Subject.ENGLISH).levelsTotal)
        assertEquals(3, insights.totalLevelsCleared)
    }

    @Test
    fun englishAndGeography_tilesUseTheirOwnCounters() {
        val insights = build(
            daily = listOf(
                day(LocalDate(2026, 12, 1)) {
                    it.copy(
                        englishTasksCompleted = 4,
                        geographyTasksCompleted = 3,
                        mathTasksCompleted = 2,
                        mathProblemsCompleted = 20,
                        readingTasksCompleted = 1,
                        readingSecondsCompleted = 125,
                        wordsReadCount = 90
                    )
                }
            )
        )
        assertEquals(4, summary(insights, Subject.ENGLISH).tasksCompleted)
        assertEquals(3, summary(insights, Subject.GEOGRAPHY).tasksCompleted)
        assertEquals(2, summary(insights, Subject.MATH).tasksCompleted)
        assertEquals(20, summary(insights, Subject.MATH).mathProblems)
        val swedish = summary(insights, Subject.SWEDISH)
        assertEquals(1, swedish.tasksCompleted)
        assertEquals(2, swedish.readingMinutes)
        assertEquals(90, swedish.wordsRead)
        assertEquals(0, summary(insights, Subject.MATH).wordsRead)
    }

    @Test
    fun parentProgressScreenTitle_usesSwedishGenitive() {
        assertEquals("Ellas utveckling", LixoStrings.parentProgressScreenTitle("Ella"))
        assertEquals("Max utveckling", LixoStrings.parentProgressScreenTitle("Max"))
        assertEquals("Nils utveckling", LixoStrings.parentProgressScreenTitle("Nils"))
        assertEquals("Boaz utveckling", LixoStrings.parentProgressScreenTitle("Boaz"))
    }
}
