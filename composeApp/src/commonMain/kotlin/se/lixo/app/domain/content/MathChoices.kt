package se.lixo.app.domain.content

import kotlin.random.Random
import se.lixo.app.domain.model.MathProblem

/**
 * Runtime choice-order shuffler for math (and other [MathProblem]-backed) tasks in
 * `MathActivityScreen`, mirroring [EnglishChoices] and [GeographyChoices].
 *
 * Sharing a single [Random] across every problem in a session guarantees that a fixed `choiceSeed`
 * produces deterministic choice positions in tests while real sessions get a fresh, uniformly
 * random order on every run.
 */
object MathChoices {

    fun shuffle(problem: MathProblem, random: Random): MathProblem =
        problem.copy(choices = problem.choices.shuffled(random))

    fun shuffleForTask(problems: List<MathProblem>, random: Random): List<MathProblem> =
        problems.map { shuffle(it, random) }
}
