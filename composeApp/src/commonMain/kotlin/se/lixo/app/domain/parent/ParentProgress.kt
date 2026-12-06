package se.lixo.app.domain.parent

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import se.lixo.app.domain.content.CourseBonusCurriculum
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import kotlin.math.roundToInt
import kotlin.time.Instant

// Pure aggregation behind the parent progress view (doc/plans/087). No Compose, no strings: kinds plus numbers only.

enum class PracticeCategory { READING_WORD, SWEDISH_CLOZE, MATH_TYPE, ENGLISH_WORD, FLAG, MAP }

data class PracticeItem(
    /** `word:<norm>` or `<subjectId>:<prompt>`. */
    val key: String,
    val subject: Subject,
    val category: PracticeCategory,
    /** Only for [PracticeCategory.MATH_TYPE]. */
    val mathType: MathProblemType?,
    /** The word, or the first line of the prompt. */
    val title: String,
    /** Syllables, or the remaining prompt lines. */
    val detail: String?,
    val occurrences: Int,
    val wrongAttempts: Int,
    val hintsUsed: Int,
    val lastSeenEpochMillis: Long,
    val masteredAtEpochMillis: Long?
)

data class SubjectSummary(
    val subject: Subject,
    val levelsCleared: Int,
    val levelsTotal: Int,
    val threeStarLevels: Int,
    val starsEarned: Int,
    /** SWEDISH readingTasks, MATH mathTasks, ENGLISH englishTasks, GEOGRAPHY geographyTasks. */
    val tasksCompleted: Int,
    /** SWEDISH only, else 0. */
    val readingMinutes: Int,
    /** SWEDISH only. */
    val wordsRead: Int,
    /** SWEDISH only: max [LevelProgress.bestWpm] of Swedish levels. */
    val bestWpm: Int,
    /** MATH only. */
    val mathProblems: Int,
    /** Sorted by occurrences desc, then last seen desc. */
    val openPractice: List<PracticeItem>,
    /** Sorted by mastered date desc. */
    val masteredPractice: List<PracticeItem>
)

data class WeekActivity(
    val weekStart: LocalDate,
    val activeDays: Int,
    val readingMinutes: Int,
    val tasks: Int,
    val avgWpm: Int?
)

enum class MilestoneKind {
    STARTED, STREAK, ACTIVE_DAYS, READING_TASKS, READING_MINUTES, WORDS_READ,
    MATH_PROBLEMS, ENGLISH_TASKS, GEOGRAPHY_TASKS, WORDS_MASTERED, PROBLEMS_MASTERED
}

data class Milestone(val date: LocalDate, val kind: MilestoneKind, val value: Int)

data class GrowthSummary(
    /** Both null unless at least 2 distinct weeks have reading-speed data. */
    val firstWpm: Int?,
    val recentWpm: Int?,
    val totalWordsRead: Int,
    val totalReadingMinutes: Int,
    val activeDays: Int,
    val wordsMastered: Int,
    val problemsMastered: Int,
    val levelsCleared: Int
)

data class ParentProgressInsights(
    /** Always all four, in [Subject.entries] order. */
    val subjects: List<SubjectSummary>,
    val totalActiveDays: Int,
    val totalLevelsCleared: Int,
    /** Oldest to newest, exactly `weeks` entries, the last one holds today. */
    val weeks: List<WeekActivity>,
    val growth: GrowthSummary,
    /** Newest first. */
    val milestones: List<Milestone>
)

object ParentProgressCalculator {

    private val readingTaskThresholds = listOf(1, 10, 25, 50, 100, 250, 500)
    private val readingMinuteThresholds = listOf(30, 60, 120, 300, 600, 1200)
    private val wordsReadThresholds = listOf(500, 1000, 2500, 5000, 10000, 25000)
    private val mathProblemThresholds = listOf(50, 100, 250, 500, 1000, 2500)
    private val englishTaskThresholds = listOf(1, 10, 25, 50, 100)
    private val geographyTaskThresholds = listOf(1, 10, 25, 50, 100)
    private val activeDayThresholds = listOf(7, 30, 50, 100, 200, 365)
    private val streakThresholds = listOf(3, 7, 14, 30, 60, 100)
    private val masteredThresholds = listOf(1, 5, 10, 25, 50, 100)

    fun build(
        profile: ChildProfile,
        dailyActivity: Collection<DailyActivityRecord>,
        struggledWords: List<StruggledWordLog>,
        mistakes: List<MathErrorLog>,
        levels: List<CampaignLevel>,
        levelProgress: Map<String, LevelProgress>,
        today: LocalDate,
        timeZone: TimeZone,
        weeks: Int = 8
    ): ParentProgressInsights {
        val records = dailyActivity
            .mapNotNull { record -> parseDate(record.calendarDateIso)?.let { it to record } }
            .sortedBy { it.first }

        // --- Practice items ---
        val wordItems = struggledWords.map { it.toPracticeItem() }
        val mistakeItems = groupMistakes(mistakes)
        val allItems = wordItems + mistakeItems
        val openBySubject = allItems.filter { it.masteredAtEpochMillis == null }.groupBy { it.subject }
        val masteredBySubject = allItems.filter { it.masteredAtEpochMillis != null }.groupBy { it.subject }

        // --- Levels (bonus levels ignored) ---
        val realLevels = levels.filterNot { CourseBonusCurriculum.isBonusLevelId(it.id) }
        val levelById = realLevels.associateBy { it.id }
        val clearedProgress = levelProgress.values.filter { it.starsEarned > 0 && it.levelId in levelById }

        val totalReadingSeconds = records.sumOf { it.second.readingSecondsCompleted }
        val summaries = Subject.entries.map { subject ->
            val subjectLevels = realLevels.filter { it.subject == subject }
            val subjectProgress = clearedProgress.filter { levelById[it.levelId]?.subject == subject }
            SubjectSummary(
                subject = subject,
                levelsCleared = subjectProgress.size,
                levelsTotal = subjectLevels.size,
                threeStarLevels = subjectProgress.count { it.starsEarned >= 3 },
                starsEarned = subjectProgress.sumOf { it.starsEarned },
                tasksCompleted = records.sumOf {
                    val r = it.second
                    when (subject) {
                        Subject.SWEDISH -> r.readingTasksCompleted
                        Subject.MATH -> r.mathTasksCompleted
                        Subject.ENGLISH -> r.englishTasksCompleted
                        Subject.GEOGRAPHY -> r.geographyTasksCompleted
                    }
                },
                readingMinutes = if (subject == Subject.SWEDISH) totalReadingSeconds / 60 else 0,
                wordsRead = if (subject == Subject.SWEDISH) records.sumOf { it.second.wordsReadCount } else 0,
                bestWpm = if (subject == Subject.SWEDISH) subjectProgress.maxOfOrNull { it.bestWpm } ?: 0 else 0,
                mathProblems = if (subject == Subject.MATH) records.sumOf { it.second.mathProblemsCompleted } else 0,
                openPractice = openBySubject[subject].orEmpty()
                    .sortedWith(compareByDescending<PracticeItem> { it.occurrences }.thenByDescending { it.lastSeenEpochMillis }),
                masteredPractice = masteredBySubject[subject].orEmpty()
                    .sortedByDescending { it.masteredAtEpochMillis ?: 0L }
            )
        }

        val activeDates = records.filter { isActive(it.second) }.map { it.first }
        val totalLevelsCleared = summaries.sumOf { it.levelsCleared }

        val weekBuckets = buildWeeks(records, today, weeks)
        val growth = buildGrowth(
            records = records,
            wordItems = wordItems,
            mistakeItems = mistakeItems,
            activeDays = activeDates.size,
            levelsCleared = totalLevelsCleared,
            totalReadingSeconds = totalReadingSeconds
        )
        val milestones = buildMilestones(profile, records, wordItems, mistakeItems, timeZone)

        return ParentProgressInsights(
            subjects = summaries,
            totalActiveDays = activeDates.size,
            totalLevelsCleared = totalLevelsCleared,
            weeks = weekBuckets,
            growth = growth,
            milestones = milestones
        )
    }

    // --- Practice items ---

    private fun StruggledWordLog.toPracticeItem(): PracticeItem = PracticeItem(
        key = "word:$wordNormalized",
        subject = Subject.SWEDISH,
        category = PracticeCategory.READING_WORD,
        mathType = null,
        title = wordNormalized,
        detail = syllables.takeIf { it.isNotBlank() },
        occurrences = encounterCount,
        wrongAttempts = 0,
        hintsUsed = 0,
        lastSeenEpochMillis = lastEncounteredEpochMillis,
        masteredAtEpochMillis = masteredAtEpochMillis
    )

    private fun groupMistakes(mistakes: List<MathErrorLog>): List<PracticeItem> =
        mistakes.groupBy { it.subject to it.problemPrompt }.map { (key, rows) ->
            val (subject, prompt) = key
            val newest = rows.maxByOrNull { it.timestampEpochMillis } ?: rows.first()
            val category = when (subject) {
                Subject.GEOGRAPHY -> if (newest.problemType == MathProblemType.MAP) PracticeCategory.MAP else PracticeCategory.FLAG
                Subject.ENGLISH -> PracticeCategory.ENGLISH_WORD
                Subject.SWEDISH -> PracticeCategory.SWEDISH_CLOZE
                Subject.MATH -> PracticeCategory.MATH_TYPE
            }
            val lines = prompt.lines()
            val allMastered = rows.all { it.masteredAtEpochMillis != null }
            PracticeItem(
                key = "${subject.id}:$prompt",
                subject = subject,
                category = category,
                mathType = if (category == PracticeCategory.MATH_TYPE) newest.problemType else null,
                title = lines.firstOrNull().orEmpty(),
                detail = lines.drop(1).joinToString(" ").trim().takeIf { it.isNotEmpty() },
                occurrences = rows.size,
                wrongAttempts = rows.sumOf { it.wrongAttemptsCount },
                hintsUsed = rows.sumOf { it.hintsUsedCount },
                lastSeenEpochMillis = rows.maxOf { it.timestampEpochMillis },
                masteredAtEpochMillis = if (allMastered) rows.maxOf { it.masteredAtEpochMillis ?: 0L } else null
            )
        }

    // --- Weeks ---

    private fun mondayOf(date: LocalDate): LocalDate = date.minus(date.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

    private fun buildWeeks(records: List<Pair<LocalDate, DailyActivityRecord>>, today: LocalDate, weeks: Int): List<WeekActivity> {
        val count = weeks.coerceAtLeast(1)
        val lastStart = mondayOf(today)
        val starts = (count - 1 downTo 0).map { lastStart.minus(it * 7, DateTimeUnit.DAY) }
        val byStart = records.groupBy { mondayOf(it.first) }
        return starts.map { start ->
            val rows = byStart[start].orEmpty().map { it.second }
            val runs = rows.sumOf { it.readingWpmRuns }
            WeekActivity(
                weekStart = start,
                activeDays = rows.count { isActive(it) },
                readingMinutes = rows.sumOf { it.readingSecondsCompleted } / 60,
                tasks = rows.sumOf { taskCount(it) },
                avgWpm = if (runs > 0) (rows.sumOf { it.readingWpmSum }.toDouble() / runs).roundToInt() else null
            )
        }
    }

    // --- Growth ---

    private fun buildGrowth(
        records: List<Pair<LocalDate, DailyActivityRecord>>,
        wordItems: List<PracticeItem>,
        mistakeItems: List<PracticeItem>,
        activeDays: Int,
        levelsCleared: Int,
        totalReadingSeconds: Int
    ): GrowthSummary {
        // (weekStart -> (sum, runs)) over all weeks that have reading-speed data.
        val wpmWeeks = records
            .groupBy { mondayOf(it.first) }
            .mapValues { (_, rows) -> rows.sumOf { it.second.readingWpmSum } to rows.sumOf { it.second.readingWpmRuns } }
            .filter { it.value.second > 0 }
            .toList()
            .sortedBy { it.first }
        var firstWpm: Int? = null
        var recentWpm: Int? = null
        if (wpmWeeks.size >= 2) {
            val earliest = wpmWeeks.first().second
            firstWpm = (earliest.first.toDouble() / earliest.second).roundToInt()
            // Latest two weeks combined; with exactly two weeks only the latest counts so "first" and "recent" differ.
            val recentWeeks = wpmWeeks.drop(1).takeLast(2)
            val sum = recentWeeks.sumOf { it.second.first }
            val runs = recentWeeks.sumOf { it.second.second }
            recentWpm = (sum.toDouble() / runs).roundToInt()
        }
        return GrowthSummary(
            firstWpm = firstWpm,
            recentWpm = recentWpm,
            totalWordsRead = records.sumOf { it.second.wordsReadCount },
            totalReadingMinutes = totalReadingSeconds / 60,
            activeDays = activeDays,
            wordsMastered = wordItems.count { it.masteredAtEpochMillis != null },
            problemsMastered = mistakeItems.count { it.masteredAtEpochMillis != null },
            levelsCleared = levelsCleared
        )
    }

    // --- Milestones ---

    private fun buildMilestones(
        profile: ChildProfile,
        records: List<Pair<LocalDate, DailyActivityRecord>>,
        wordItems: List<PracticeItem>,
        mistakeItems: List<PracticeItem>,
        timeZone: TimeZone
    ): List<Milestone> {
        val result = mutableListOf<Milestone>()

        var readingTasks = 0
        var readingSeconds = 0
        var words = 0
        var mathProblems = 0
        var english = 0
        var geography = 0
        var activeDays = 0
        var streak = 0
        var previousActive: LocalDate? = null
        // Highest threshold index already emitted per kind.
        val emitted = mutableMapOf<MilestoneKind, Int>()

        fun reach(kind: MilestoneKind, thresholds: List<Int>, total: Int, date: LocalDate) {
            var next = emitted[kind] ?: 0
            while (next < thresholds.size && total >= thresholds[next]) {
                result.add(Milestone(date, kind, thresholds[next]))
                next++
            }
            emitted[kind] = next
        }

        for ((date, r) in records) {
            readingTasks += r.readingTasksCompleted
            readingSeconds += r.readingSecondsCompleted
            words += r.wordsReadCount
            mathProblems += r.mathProblemsCompleted
            english += r.englishTasksCompleted
            geography += r.geographyTasksCompleted
            reach(MilestoneKind.READING_TASKS, readingTaskThresholds, readingTasks, date)
            reach(MilestoneKind.READING_MINUTES, readingMinuteThresholds, readingSeconds / 60, date)
            reach(MilestoneKind.WORDS_READ, wordsReadThresholds, words, date)
            reach(MilestoneKind.MATH_PROBLEMS, mathProblemThresholds, mathProblems, date)
            reach(MilestoneKind.ENGLISH_TASKS, englishTaskThresholds, english, date)
            reach(MilestoneKind.GEOGRAPHY_TASKS, geographyTaskThresholds, geography, date)
            if (isActive(r)) {
                activeDays++
                streak = if (previousActive != null && previousActive.plus(1, DateTimeUnit.DAY) == date) streak + 1 else 1
                previousActive = date
                reach(MilestoneKind.ACTIVE_DAYS, activeDayThresholds, activeDays, date)
                reach(MilestoneKind.STREAK, streakThresholds, streak, date)
            }
        }

        fun masteredMilestones(kind: MilestoneKind, items: List<PracticeItem>) {
            val dates = items.mapNotNull { it.masteredAtEpochMillis }.sorted()
            masteredThresholds.filter { it <= dates.size }.forEach { n ->
                result.add(Milestone(dateOf(dates[n - 1], timeZone), kind, n))
            }
        }
        masteredMilestones(MilestoneKind.WORDS_MASTERED, wordItems)
        masteredMilestones(MilestoneKind.PROBLEMS_MASTERED, mistakeItems)

        if (profile.createdAtEpochMillis > 0L) {
            result.add(Milestone(dateOf(profile.createdAtEpochMillis, timeZone), MilestoneKind.STARTED, 0))
        }

        // Newest first; on the same date the later (higher-ranked) kind first, then the larger value.
        return result.sortedWith(
            compareByDescending<Milestone> { it.date }
                .thenByDescending { it.kind.ordinal }
                .thenByDescending { it.value }
        )
    }

    // --- Helpers ---

    private fun dateOf(epochMillis: Long, timeZone: TimeZone): LocalDate =
        Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone).date

    private fun parseDate(iso: String): LocalDate? = try {
        LocalDate.parse(iso)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun isActive(r: DailyActivityRecord): Boolean =
        r.readingSecondsCompleted > 0 || r.readingTasksCompleted > 0 || r.mathTasksCompleted > 0 ||
            r.mathProblemsCompleted > 0 || r.englishTasksCompleted > 0 || r.geographyTasksCompleted > 0

    private fun taskCount(r: DailyActivityRecord): Int =
        r.readingTasksCompleted + r.mathTasksCompleted + r.englishTasksCompleted + r.geographyTasksCompleted
}
