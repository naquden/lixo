package se.lixo.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.afterPracticeRun

/**
 * Streak-day rule: >=1 reading task AND >=1 non-reading practice task (math OR English OR geography),
 * while the per-subject counters stay separate for the parent dashboard (doc/plans/087).
 */
class CalendarDayStreakTest {
    private val engine = ProgressionAndGiftEngine(random = Random(1))
    private val day = "2026-12-06"

    private fun record() = DailyActivityRecord(profileId = "p", calendarDateIso = day)

    private fun DailyActivityRecord.read() = copy(readingTasksCompleted = readingTasksCompleted + 1)

    private fun incremented(today: DailyActivityRecord) = engine.evaluateCalendarDayStreak(
        currentStreakDays = 0,
        bestStreakDays = 0,
        lastStreakDateIso = null,
        todayActivity = today
    ).incrementedToday

    @Test
    fun readingPlusEnglish_isStreakDay() {
        val today = record().read().afterPracticeRun(Subject.ENGLISH, 8)
        assertTrue(incremented(today))
        assertEquals(1, today.englishTasksCompleted)
        assertEquals(0, today.mathTasksCompleted)
    }

    @Test
    fun readingPlusGeography_isStreakDay() {
        assertTrue(incremented(record().read().afterPracticeRun(Subject.GEOGRAPHY, 8)))
    }

    @Test
    fun readingPlusMath_isStreakDay() {
        assertTrue(incremented(record().read().afterPracticeRun(Subject.MATH, 8)))
    }

    @Test
    fun readingAlone_isNotStreakDay() {
        assertFalse(incremented(record().read()))
    }

    @Test
    fun englishAlone_isNotStreakDay() {
        assertFalse(incremented(record().afterPracticeRun(Subject.ENGLISH, 8)))
    }

    @Test
    fun mathAlone_isNotStreakDay() {
        assertFalse(incremented(record().afterPracticeRun(Subject.MATH, 8)))
    }

    @Test
    fun swedishBonus_countsAsReading_notAsPractice() {
        val swedishBonusOnly = record().afterPracticeRun(Subject.SWEDISH, 8)
        assertFalse(incremented(swedishBonusOnly))
        assertTrue(incremented(swedishBonusOnly.afterPracticeRun(Subject.ENGLISH, 8)))
    }

    @Test
    fun orderOfPlay_doesNotMatter() {
        val englishThenReading = record().afterPracticeRun(Subject.ENGLISH, 8).read()
        val readingThenEnglish = record().read().afterPracticeRun(Subject.ENGLISH, 8)
        assertTrue(incremented(englishThenReading))
        assertTrue(incremented(readingThenEnglish))
    }
}
