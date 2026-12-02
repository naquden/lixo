package se.lixo.app.geography

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import se.lixo.app.domain.content.GeographyChoices
import se.lixo.app.domain.content.GeographyCurriculum
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.engine.MathProblemAttemptState
import se.lixo.app.domain.model.BalanceConfig

/**
 * Course stars (plan 082) via `MathEngine.evaluateMathSession`, shared by math, English, flags, the
 * map course and the "?" bonus: 3 stars = every question right on the first try and within
 * `timeRequirementSeconds`; 2 stars = at least 75 % right on the first try (6 of 8); otherwise 1
 * star. Using a hint means the question is not a first try.
 */
class GeographyStarsTest {

    private val level = GeographyCurriculum.buildLevel(1)
    private val problems = GeographyChoices.buildProblems(
        GeographyCurriculum.buildQuestions(1),
        Random(0)
    )
    private val engine = MathEngine()

    private val fast get() = level.timeRequirementSeconds
    private val slow get() = level.timeRequirementSeconds + 1

    private fun evaluate(states: List<MathProblemAttemptState>, elapsed: Int) =
        engine.evaluateMathSession(states, elapsed, level.timeRequirementSeconds, isTimedChallenge = true)

    /** First [firstTry] problems solved cleanly, the rest after one wrong attempt. */
    private fun solved(firstTry: Int) = problems.mapIndexed { idx, p ->
        if (idx < firstTry) MathProblemAttemptState(p, isSolved = true)
        else MathProblemAttemptState(p, wrongAttempts = 1, hintsRevealed = 1, isSolved = true)
    }

    @Test
    fun level1_hasEightProblems_twoStarThresholds() {
        assertEquals(8, problems.size)
        assertEquals(6, BalanceConfig.courseTwoStarMinFirstTry(8))
        assertEquals(8, BalanceConfig.courseTwoStarMinFirstTry(10))
        assertEquals(1, BalanceConfig.courseTwoStarMinFirstTry(1))
        assertEquals(3, BalanceConfig.courseTwoStarMinFirstTry(3))
    }

    @Test
    fun allFirstTry_underTime_givesThreeStars() {
        val result = evaluate(solved(8), fast)
        assertEquals(3, result.starsEarned)
        assertEquals(8, result.firstTryCorrectCount)
        assertTrue(result.completedTimedChallenge)
    }

    @Test
    fun allFirstTry_overTime_givesTwoStars() {
        val result = evaluate(solved(8), slow)
        assertEquals(2, result.starsEarned)
        assertFalse(result.completedTimedChallenge)
    }

    @Test
    fun sixOfEightFirstTry_underTime_givesTwoStars() {
        val result = evaluate(solved(6), fast)
        assertEquals(2, result.starsEarned)
        assertTrue(result.completedTimedChallenge)
    }

    @Test
    fun fiveOfEightFirstTry_underTime_givesOneStar() {
        val result = evaluate(solved(5), fast)
        assertEquals(1, result.starsEarned)
        assertFalse(result.completedTimedChallenge)
    }

    @Test
    fun guessingEveryQuestion_fast_givesOneStar_noTimedBadge() {
        val states = problems.mapIndexed { idx, p ->
            MathProblemAttemptState(
                p,
                wrongAttempts = idx % 3 + 1,
                hintsRevealed = minOf(idx % 3 + 1, 2),
                isSolved = true
            )
        }
        val result = evaluate(states, 1)
        assertEquals(1, result.starsEarned)
        assertEquals(0, result.firstTryCorrectCount)
        assertFalse(result.completedTimedChallenge)
    }

    @Test
    fun stepOneHintOnly_isNotFirstTry() {
        val states = problems.map { MathProblemAttemptState(it, hintsRevealed = 1, isSolved = true) }
        val result = evaluate(states, fast)
        assertEquals(0, result.firstTryCorrectCount)
        assertEquals(1, result.starsEarned)
    }

    @Test
    fun hintOnThreeQuestions_notFirstTry_givesOneStar() {
        val states = problems.mapIndexed { idx, p ->
            if (idx < 3) MathProblemAttemptState(p, hintsRevealed = 1, isSolved = true)
            else MathProblemAttemptState(p, isSolved = true)
        }
        val result = evaluate(states, fast)
        assertEquals(5, result.firstTryCorrectCount)
        assertEquals(1, result.starsEarned)
    }

    @Test
    fun unsolvedProblem_isNeverFirstTry() {
        assertFalse(MathProblemAttemptState(problems[0]).solvedOnFirstTry)
    }
}
