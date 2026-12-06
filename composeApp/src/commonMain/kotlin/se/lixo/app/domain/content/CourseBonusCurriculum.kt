package se.lixo.app.domain.content

import kotlin.random.Random
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.Course
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathProblem
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.SWEDISH_CLOZE_PROMPT_PREFIX
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType

/**
 * End-of-course "?" bonus challenge (feature 057):
 * Unlocked once the final level of a [Course] is completed (>= 1 star). Generates a 10-question
 * randomized review level from that course's pool across all four subjects (Geography, English,
 * Math, and Swedish).
 *
 * Reward tiering by result (plan 082, first-try accuracy):
 * - Every question right on the first try (3 stars, no time requirement) -> [Rarity.EPIC]
 * - At least [se.lixo.app.domain.model.BalanceConfig.COURSE_TWO_STAR_FIRST_TRY_RATIO] of the
 *   questions right on the first try (2 stars) -> [Rarity.RARE]
 * - Otherwise (1 star) -> [Rarity.UNCOMMON]
 */
object CourseBonusCurriculum {

    const val BONUS_LEVEL_ID_PREFIX = "bonus_"
    const val QUESTION_COUNT = 10
    const val BONUS_TIME_SECONDS = 120

    fun bonusLevelId(courseId: String): String = "$BONUS_LEVEL_ID_PREFIX$courseId"

    fun isBonusLevelId(levelId: String): Boolean = levelId.startsWith(BONUS_LEVEL_ID_PREFIX)

    fun finalLevelForCourse(courseId: String, levels: List<CampaignLevel>): CampaignLevel? =
        levels.filter { it.courseId == courseId }.maxByOrNull { it.order }

    /**
     * The "?" bonus level that ends [subject]'s map (plan 071 Legendary ladder). Normally the
     * highest-order course of the subject; Geography is pinned to the flag course `course_geo_1`
     * (plan 079) so the second, parallel map course doesn't move the Geography Legendary
     * achievement. The map course's own "?" gives the normal course-bonus rewards.
     */
    fun finalBonusLevelIdForSubject(subject: Subject, levels: List<CampaignLevel>): String? {
        if (subject == Subject.GEOGRAPHY) {
            val pinned = levels.filter { it.subject == subject && it.courseId == GeographyCurriculum.COURSE_ID }
            if (pinned.isNotEmpty()) return bonusLevelId(GeographyCurriculum.COURSE_ID)
        }
        val finalLevel = levels.filter { it.subject == subject }.maxByOrNull { it.order } ?: return null
        return bonusLevelId(finalLevel.courseId)
    }

    fun isFinalMapBonusLevel(levelId: String, subject: Subject, levels: List<CampaignLevel>): Boolean =
        levelId == finalBonusLevelIdForSubject(subject, levels)

    fun isCourseCompleted(
        courseId: String,
        levels: List<CampaignLevel>,
        progressByLevelId: Map<String, LevelProgress>
    ): Boolean {
        val finalLevel = finalLevelForCourse(courseId, levels) ?: return false
        return (progressByLevelId[finalLevel.id]?.starsEarned ?: 0) >= 1
    }

    /**
     * Plan 078: whether every real (non-"?" bonus) level of [subject]'s map has 3 stars. False
     * when [levels] has no level for the subject, or any level is missing progress / below 3 stars.
     */
    fun isSubjectFullyMastered(
        subject: Subject,
        levels: List<CampaignLevel>,
        progressByLevelId: Map<String, LevelProgress>
    ): Boolean {
        val subjectLevels = levels.filter { it.subject == subject && !isBonusLevelId(it.id) }
        if (subjectLevels.isEmpty()) return false
        return subjectLevels.all { (progressByLevelId[it.id]?.starsEarned ?: 0) >= 3 }
    }

    fun rewardRarityForStars(starsEarned: Int): Rarity = when (starsEarned) {
        3 -> Rarity.EPIC
        2 -> Rarity.RARE
        else -> Rarity.UNCOMMON
    }

    /** Plan 082: all [totalProblems] right on the first try gives 3 stars (no time requirement); otherwise the engine's stars, capped at 2. */
    fun effectiveStarsForBonusRun(starsEarnedFromEngine: Int, firstTryCorrectCount: Int, totalProblems: Int): Int =
        if (totalProblems > 0 && firstTryCorrectCount >= totalProblems) 3 else starsEarnedFromEngine.coerceIn(1, 2)

    /** Stars a math-screen run awards and shows: [effectiveStarsForBonusRun] on "?" bonus levels, else the engine's stars. */
    fun starsForMathRun(levelId: String, starsEarnedFromEngine: Int, firstTryCorrectCount: Int, totalProblems: Int): Int =
        if (isBonusLevelId(levelId)) {
            effectiveStarsForBonusRun(starsEarnedFromEngine, firstTryCorrectCount, totalProblems)
        } else {
            starsEarnedFromEngine
        }

    fun buildBonusLevelAndTask(
        course: Course,
        levels: List<CampaignLevel>,
        tasksById: Map<String, HomeworkTask>,
        random: Random = Random.Default
    ): Pair<CampaignLevel, HomeworkTask> {
        val courseLevels = levels.filter { it.courseId == course.id }.sortedBy { it.order }
        val finalLevel = courseLevels.lastOrNull()
            ?: error("Course ${course.id} has no levels")
        val courseTasks = courseLevels.mapNotNull { tasksById[it.taskId] }

        val bonusId = bonusLevelId(course.id)
        val taskId = "task_$bonusId"
        val bonusLevel = CampaignLevel(
            id = bonusId,
            courseId = course.id,
            order = finalLevel.order,
            title = "Slumpbana: ${course.title}",
            biomeNameSv = finalLevel.biomeNameSv,
            subject = course.subject,
            difficulty = finalLevel.difficulty,
            timeRequirementSeconds = BONUS_TIME_SECONDS,
            referenceWpm = finalLevel.referenceWpm,
            taskId = taskId
        )

        val bonusTask = when (course.subject) {
            Subject.GEOGRAPHY -> if (courseTasks.any { it.mapQuestions.isNotEmpty() }) {
                // Plan 079: the map course's "?" re-asks 10 of its map questions on their own viewports.
                val allMap = courseTasks
                    .flatMap { it.mapQuestions }
                    .distinctBy { it.countryIso2 }
                val picked = sampleToCount(allMap, QUESTION_COUNT, random)
                HomeworkTask(
                    id = taskId,
                    levelId = bonusId,
                    type = TaskType.GEOGRAPHY_MAP,
                    subject = Subject.GEOGRAPHY,
                    mapQuestions = picked
                )
            } else {
                val allFlags = courseTasks
                    .flatMap { it.flagQuestions }
                    .distinctBy { it.countryIso2 }
                val picked = sampleToCount(allFlags, QUESTION_COUNT, random)
                HomeworkTask(
                    id = taskId,
                    levelId = bonusId,
                    type = TaskType.GEOGRAPHY_FLAGS,
                    subject = Subject.GEOGRAPHY,
                    flagQuestions = picked
                )
            }
            Subject.ENGLISH -> {
                val advancedLevels = courseLevels.filter { it.order >= 55 }
                val sourceTasks = if (advancedLevels.isNotEmpty()) {
                    advancedLevels.mapNotNull { tasksById[it.taskId] }
                } else {
                    courseTasks
                }
                val allGlosor = sourceTasks
                    .flatMap { it.englishItems }
                    .distinctBy { it.englishWord.lowercase() }
                val picked = sampleToCount(allGlosor, QUESTION_COUNT, random)
                HomeworkTask(
                    id = taskId,
                    levelId = bonusId,
                    type = TaskType.ENGLISH_VOCAB,
                    subject = Subject.ENGLISH,
                    englishItems = picked
                )
            }
            Subject.MATH -> {
                val allProblems = courseTasks
                    .flatMap { it.mathProblems }
                    .distinctBy { it.promptSv }
                val picked = sampleToCount(allProblems, QUESTION_COUNT, random)
                HomeworkTask(
                    id = taskId,
                    levelId = bonusId,
                    type = TaskType.MATH,
                    subject = Subject.MATH,
                    mathProblems = picked
                )
            }
            Subject.SWEDISH -> {
                val problems = buildSwedishClozeProblems(
                    stories = courseTasks.mapNotNull { it.textContent },
                    count = QUESTION_COUNT,
                    random = random
                )
                HomeworkTask(
                    id = taskId,
                    levelId = bonusId,
                    type = TaskType.MATH,
                    subject = Subject.SWEDISH,
                    mathProblems = problems
                )
            }
        }

        return bonusLevel to bonusTask
    }

    private fun <T> sampleToCount(pool: List<T>, count: Int, random: Random): List<T> {
        if (pool.isEmpty()) return emptyList()
        val shuffled = pool.shuffled(random)
        if (shuffled.size >= count) return shuffled.take(count)
        return List(count) { idx -> shuffled[idx % shuffled.size] }
    }

    private val swedishWordRegex = Regex("""[A-Za-zÅÄÖåäö]{4,}""")

    private fun buildSwedishClozeProblems(
        stories: List<String>,
        count: Int,
        random: Random
    ): List<MathProblem> {
        val sentences = stories
            .flatMap { it.split(Regex("""(?<=[.!?])\s+""")) }
            .map { it.trim() }
            .filter { it.length >= 16 }

        val allWords = stories
            .flatMap { swedishWordRegex.findAll(it).map { m -> m.value.lowercase() }.toList() }
            .distinct()
            .ifEmpty { listOf("skogen", "stjärna", "katten", "boken", "lykta", "slott") }

        val candidates = mutableListOf<Pair<String, String>>() // (maskedSentence, targetLower)
        for (sentence in sentences.shuffled(random)) {
            val matches = swedishWordRegex.findAll(sentence).toList()
            // Prefer middle/end words (>= 4 chars) so sentence start capitalization isn't a giveaway.
            val pick = matches.drop(1).ifEmpty { matches }.randomOrNull(random) ?: continue
            val masked = sentence.replaceRange(pick.range, "_____")
            candidates += masked to pick.value.lowercase()
            if (candidates.size >= count * 2) break
        }

        val chosen = sampleToCount(candidates, count, random)
        return chosen.mapIndexed { idx, (masked, target) ->
            val distractors = allWords
                .filter { it != target }
                .shuffled(random)
                .take(3)
            val choices = (distractors + target).shuffled(random)
            MathProblem(
                id = "sv_bonus_q_${idx + 1}",
                type = MathProblemType.WORD_PROBLEM,
                promptSv = "$SWEDISH_CLOZE_PROMPT_PREFIX\n\"$masked\"",
                correctAnswer = target,
                choices = choices,
                hintStep1Sv = "Ordet börjar på '${target.first().uppercaseChar()}'.",
                hintStep2Sv = "Ordet har ${target.length} bokstäver."
            )
        }
    }
}
