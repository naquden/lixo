package se.lixo.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import se.lixo.app.domain.content.MathCurriculum
import se.lixo.app.domain.model.MathProblem
import se.lixo.app.domain.model.MathProblemType

/** Plan 077: the correct answer must not give itself away through its last digit. */
class MathAnswerDigitsTest {

    private fun problems(n: Int): List<MathProblem> = MathCurriculum.buildMathProblems(n, MathCurriculum.orderForMathIndex(n))

    @Test
    fun twoStepWordProblems_haveVariedLastDigits() {
        for (n in 96..98) {
            val answers = problems(n).filter { it.type == MathProblemType.WORD_PROBLEM }
            assertEquals(10, answers.size, "n=$n")
            val digits = answers.map { it.correctAnswer.toInt() % 10 }
            assertTrue(digits.distinct().size >= 5, "n=$n last digits=$digits should have at least 5 distinct values")
            digits.groupingBy { it }.eachCount().forEach { (d, count) ->
                assertTrue(count <= 3, "n=$n last digit $d appears $count times in $digits")
            }
        }
    }

    @Test
    fun twoStepWordProblems_arithmeticIsCorrect() {
        val number = Regex("\\d+")
        for (n in 96..100) {
            for (p in problems(n).filter { it.type == MathProblemType.WORD_PROBLEM }) {
                val nums = number.findAll(p.promptSv).map { it.value.toInt() }.toList()
                assertEquals(3, nums.size, "n=$n id=${p.id} prompt=${p.promptSv}")
                val (a, b, c) = nums
                val answer = p.correctAnswer.toInt()
                assertEquals(a + b - c, answer, "n=$n id=${p.id} prompt=${p.promptSv}")
                assertTrue(answer in 10..60, "n=$n id=${p.id} answer=$answer out of range")
                assertTrue(c < a + b, "n=$n id=${p.id} c=$c must be less than a+b=${a + b}")
                assertTrue(p.correctAnswer in p.choices, "n=$n id=${p.id} choices=${p.choices}")
            }
        }
    }

    @Test
    fun noLevel_hasConstantAnswerLastDigit() {
        for (n in 1..MathCurriculum.MATH_LEVEL_COUNT) {
            val digits = problems(n)
                .filter { it.type != MathProblemType.MONEY && it.type != MathProblemType.CLOCK }
                .map { it.correctAnswer.toInt() % 10 }
            if (digits.isEmpty()) continue
            // Clock levels only have a couple of numeric (repetition) questions, so cap the requirement by their count.
            val required = minOf(3, digits.size)
            assertTrue(digits.distinct().size >= required, "n=$n last digits=$digits should have at least $required distinct values")
        }
    }
}
