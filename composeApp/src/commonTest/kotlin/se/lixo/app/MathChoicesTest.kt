package se.lixo.app

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import se.lixo.app.domain.content.MathChoices
import se.lixo.app.domain.content.MathCurriculum
import se.lixo.app.domain.model.MathProblemType

class MathChoicesTest {

    @Test
    fun allCurriculumLevels_haveFourDistinctValidChoicesContainingCorrect() {
        for (n in 1..MathCurriculum.MATH_LEVEL_COUNT) {
            val spec = MathCurriculum.mathLevelSpec(n)
            val problems = MathCurriculum.buildMathProblems(n, spec.order)
            assertEquals(spec.questionCount, problems.size, "n=$n")
            for (p in problems) {
                assertEquals(4, p.choices.size, "n=$n id=${p.id}")
                assertEquals(4, p.choices.distinct().size, "n=$n id=${p.id} choices=${p.choices}")
                assertTrue(p.correctAnswer in p.choices, "n=$n id=${p.id} choices=${p.choices}")
                if (p.type != MathProblemType.CLOCK) {
                    p.choices.forEach { c ->
                        val v = c.toInt()
                        assertTrue(v >= 0, "n=$n id=${p.id} negative choice $v")
                    }
                }
            }
        }
    }

    @Test
    fun numericAndMoneyAnswers_areNotAlwaysSecondSmallest() {
        val rankCounts = IntArray(4)
        for (n in 1..MathCurriculum.MATH_LEVEL_COUNT) {
            val spec = MathCurriculum.mathLevelSpec(n)
            for (p in MathCurriculum.buildMathProblems(n, spec.order)) {
                if (p.type == MathProblemType.CLOCK) continue
                val ans = p.correctAnswer.toInt()
                val sorted = p.choices.map { it.toInt() }.sorted()
                val rank = sorted.indexOf(ans)
                assertTrue(rank in 0..3)
                rankCounts[rank]++
            }
        }
        val total = rankCounts.sum()
        // Every rank (smallest, 2nd, 3rd, largest) should appear meaningfully (~25% each).
        rankCounts.forEachIndexed { rank, count ->
            assertTrue(
                count in (total * 15 / 100)..(total * 35 / 100),
                "rank $rank count=$count out of $total should be roughly uniform"
            )
        }
    }

    @Test
    fun curriculumPositions_doNotFollowCyclicRotationOrEvenFirstQuestionBias() {
        val firstQuestionCounts = IntArray(4)
        var cyclicMatches = 0
        var totalTransitions = 0

        for (n in 1..MathCurriculum.MATH_LEVEL_COUNT) {
            val spec = MathCurriculum.mathLevelSpec(n)
            val problems = MathCurriculum.buildMathProblems(n, spec.order)
            val indices = problems.map { it.choices.indexOf(it.correctAnswer) }
            firstQuestionCounts[indices.first()]++
            for (i in 0 until indices.size - 1) {
                totalTransitions++
                if (indices[i + 1] == (indices[i] + 1) % 4) cyclicMatches++
            }
        }

        // First question across all 100 levels should land in every slot 0..3.
        firstQuestionCounts.forEachIndexed { idx, count ->
            assertTrue(count >= 12, "first-question slot $idx count=$count should not be biased")
        }
        // Under uniform randomness, (prev + 1) % 4 happens ~25% of the time, never 100%.
        assertTrue(
            cyclicMatches in (totalTransitions * 15 / 100)..(totalTransitions * 35 / 100),
            "cyclicMatches=$cyclicMatches out of $totalTransitions should be ~25%"
        )
    }

    @Test
    fun runtimeShuffle_uniformPositionDistributionAndNoCyclicPattern() {
        val spec = MathCurriculum.mathLevelSpec(1)
        val problems = MathCurriculum.buildMathProblems(1, spec.order)
        val firstProblem = problems.first()

        val counts = IntArray(4)
        for (seed in 0L until 400L) {
            val shuffled = MathChoices.shuffle(firstProblem, Random(seed))
            assertEquals(firstProblem.choices.toSet(), shuffled.choices.toSet())
            val idx = shuffled.choices.indexOf(shuffled.correctAnswer)
            counts[idx]++
        }
        counts.forEachIndexed { idx, count ->
            assertTrue(count in 60..140, "index $idx count=$count should be in [60, 140]")
        }
    }

    @Test
    fun runtimeShuffle_deterministicForFixedSeed() {
        val spec = MathCurriculum.mathLevelSpec(1)
        val problems = MathCurriculum.buildMathProblems(1, spec.order)

        val first = MathChoices.shuffleForTask(problems, Random(42))
        val second = MathChoices.shuffleForTask(problems, Random(42))
        assertEquals(first, second)
    }
}
