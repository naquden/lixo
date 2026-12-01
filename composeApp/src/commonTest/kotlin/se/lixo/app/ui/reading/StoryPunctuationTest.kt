package se.lixo.app.ui.reading

import kotlin.test.Test
import kotlin.test.assertEquals
import se.lixo.app.ui.components.reading.storyWordSegments

class StoryPunctuationTest {

    @Test
    fun trailingPeriod_isEnlarged() {
        assertEquals(listOf("katten" to false, "." to true), storyWordSegments("katten."))
    }

    @Test
    fun trailingComma_isEnlarged() {
        assertEquals(listOf("sa" to false, "," to true), storyWordSegments("sa,"))
    }

    @Test
    fun quotedWord_enlargesOnlyThePeriod() {
        assertEquals(
            listOf("\"Hej" to false, "." to true, "\"" to false),
            storyWordSegments("\"Hej.\"")
        )
    }

    @Test
    fun ellipsis_enlargesEveryDot() {
        assertEquals(listOf("Sen" to false, "..." to true), storyWordSegments("Sen..."))
    }

    @Test
    fun abbreviation_enlargesOnlyFinalPeriod() {
        assertEquals(listOf("t.ex" to false, "." to true), storyWordSegments("t.ex."))
    }

    @Test
    fun midTokenComma_staysNormal() {
        assertEquals(listOf("3,5" to false), storyWordSegments("3,5"))
    }

    @Test
    fun exclamationAndQuestionMarks_areNotEnlarged() {
        assertEquals(listOf("Hej!" to false), storyWordSegments("Hej!"))
        assertEquals(listOf("Va?" to false), storyWordSegments("Va?"))
    }

    @Test
    fun plainWord_isSingleNormalRun() {
        assertEquals(listOf("Lixo" to false), storyWordSegments("Lixo"))
    }

    @Test
    fun joiningSegments_givesBackDisplayText() {
        listOf("katten.", "sa,", "\"Hej.\"", "Sen...", "t.ex.", "3,5", "Hej!", "Va?", "Lixo", "...", ".", "a.,b", "")
            .forEach { text ->
                assertEquals(text, storyWordSegments(text).joinToString("") { it.first })
            }
    }
}
