package se.lixo.app.geography

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import se.lixo.app.domain.content.GeographyMapChoices
import se.lixo.app.domain.content.GeographyMapCurriculum
import se.lixo.app.domain.model.MapQuestion
import se.lixo.app.domain.model.MathProblemType

class GeographyMapChoicesTest {

    @Test
    fun buildProblems_mapsQuestionToMapProblem() {
        val problems = GeographyMapChoices.buildProblems(listOf(MapQuestion("q1", "SE", "norden")))

        assertEquals(1, problems.size)
        val problem = problems.single()
        assertEquals(MathProblemType.MAP, problem.type)
        assertEquals("Klicka på Sverige på kartan!", problem.promptSv)
        assertEquals("Sverige", problem.promptEmphasisSv)
        assertEquals("se", problem.correctAnswer)
        assertTrue(problem.choices.isEmpty())
        assertEquals("norden", problem.mapViewportId)
        assertEquals("Sverige ligger i Norden.", problem.hintStep1Sv)
        assertEquals("Titta inom ringen!", problem.hintStep2Sv)
    }

    @Test
    fun sanitize_dropsUnknownCountryViewportAndBlankId() {
        val questions = listOf(
            MapQuestion("ok", "no", "norden"),
            MapQuestion("", "no", "norden"),
            MapQuestion("bad_country", "zz", "norden"),
            MapQuestion("bad_viewport", "no", "moon")
        )

        assertEquals(listOf("ok"), GeographyMapChoices.sanitize(questions).map { it.id })
    }

    @Test
    fun seededCurriculum_questionsAreAllValid() {
        (1..GeographyMapCurriculum.LEVEL_COUNT).forEach { idx ->
            val questions = GeographyMapCurriculum.buildQuestions(idx)
            assertEquals(questions.size, GeographyMapChoices.buildProblems(questions).size, "level $idx")
        }
    }

    @Test
    fun joinSv_usesSwedishListFormatting() {
        assertEquals("", GeographyMapChoices.joinSv(emptyList()))
        assertEquals("Norge", GeographyMapChoices.joinSv(listOf("Norge")))
        assertEquals("Finland och Norge", GeographyMapChoices.joinSv(listOf("Finland", "Norge")))
        assertEquals("A, B och C", GeographyMapChoices.joinSv(listOf("A", "B", "C")))
    }

    @Test
    fun neighboursFeedback_listsNamesAlphabetically_orExplainsIslands() {
        assertEquals(
            "Grannländer: Finland och Norge.",
            GeographyMapChoices.neighboursFeedbackSv("Sverige", listOf("no", "fi"))
        )
        assertEquals(
            "Island har inga grannländer på land – landet omges av hav.",
            GeographyMapChoices.neighboursFeedbackSv("Island", emptyList())
        )
    }
}
