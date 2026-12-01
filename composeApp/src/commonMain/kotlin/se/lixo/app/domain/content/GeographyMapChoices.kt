package se.lixo.app.domain.content

import se.lixo.app.domain.model.MapQuestion
import se.lixo.app.domain.model.MathProblem
import se.lixo.app.domain.model.MathProblemType

/**
 * Builds [MathProblem]s (type [MathProblemType.MAP]) from geography [MapQuestion]s for the map
 * course (plan 079). The map course has no multiple choice: the child taps a country, and the
 * "choice" is that country's lowercase iso2, compared against [MathProblem.correctAnswer] by the
 * usual `MathEngine.checkAnswer` string comparison.
 */
object GeographyMapChoices {
    /**
     * A [MapQuestion] is valid when it has a non-blank [MapQuestion.id], its country resolves via
     * [GeographyCountries.find] and its viewport resolves via [MapViewport.find]. Like
     * [GeographyChoices.isValid], this is what makes remote content safe.
     */
    fun isValid(q: MapQuestion): Boolean =
        q.id.isNotBlank() &&
            GeographyCountries.find(q.countryIso2) != null &&
            MapViewport.find(q.viewportId) != null

    /** Keeps only [isValid] questions, in order, with the iso code lowercased. */
    fun sanitize(questions: List<MapQuestion>): List<MapQuestion> =
        questions.filter(::isValid).map { it.copy(countryIso2 = it.countryIso2.lowercase()) }

    /** One [MathProblem] per valid [MapQuestion], in order. */
    fun buildProblems(questions: List<MapQuestion>): List<MathProblem> =
        sanitize(questions).mapNotNull { q ->
            val country = GeographyCountries.find(q.countryIso2) ?: return@mapNotNull null
            MathProblem(
                id = q.id,
                type = MathProblemType.MAP,
                promptSv = "Klicka på ${country.nameSv} på kartan!",
                correctAnswer = q.countryIso2,
                choices = emptyList(),
                hintStep1Sv = "${country.nameSv} ligger i ${country.region.swedishName}.",
                hintStep2Sv = "Titta inom ringen!",
                promptEmphasisSv = country.nameSv,
                mapViewportId = q.viewportId
            )
        }

    /** "A", "A och B", "A, B och C": Swedish list formatting, no Oxford comma. Empty input gives "". */
    fun joinSv(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " och " + items.last()
    }

    /**
     * The feedback line shown after a correct tap: "Grannländer: Finland och Norge." for a country
     * with land neighbours, otherwise "<name> har inga grannländer på land – landet omges av hav."
     * [neighbourIso2] are the land neighbours (from `WorldMapData.neighboursOf`); unknown codes are
     * skipped and the names are listed alphabetically.
     */
    fun neighboursFeedbackSv(nameSv: String, neighbourIso2: List<String>): String {
        val names = neighbourIso2.mapNotNull { GeographyCountries.find(it)?.nameSv }.sorted()
        if (names.isEmpty()) return "$nameSv har inga grannländer på land – landet omges av hav."
        return "Grannländer: ${joinSv(names)}."
    }
}
