package se.lixo.app

import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.afterPracticeRun
import se.lixo.app.domain.model.inferPracticeSubject
import kotlin.test.Test
import kotlin.test.assertEquals

/** doc/plans/087: subject of practice mistakes and per-subject daily counters. */
class PracticeSubjectTest {

    @Test
    fun inferPracticeSubject_coversAllBranches() {
        assertEquals(Subject.GEOGRAPHY, inferPracticeSubject(MathProblemType.FLAG, "Vilken flagga har Peru?"))
        assertEquals(Subject.GEOGRAPHY, inferPracticeSubject(MathProblemType.MAP, "Klicka på Peru på kartan!"))
        assertEquals(
            Subject.ENGLISH,
            inferPracticeSubject(MathProblemType.WORD_PROBLEM, "Vad betyder ordet \"dog\"?\n(I have a dog.)")
        )
        assertEquals(
            Subject.SWEDISH,
            inferPracticeSubject(MathProblemType.WORD_PROBLEM, "Vilket ord saknas?\n\"k_tten\"")
        )
        assertEquals(
            Subject.MATH,
            inferPracticeSubject(MathProblemType.WORD_PROBLEM, "Lisa har 5 äpplen och får 3 till. Hur många har hon?")
        )
        assertEquals(Subject.MATH, inferPracticeSubject(MathProblemType.ADDITION, "Vad betyder ordet 5 + 7?"))
    }

    @Test
    fun mathErrorLog_defaultsSubjectFromTypeAndPrompt() {
        val flag = MathErrorLog("1", "p", MathProblemType.FLAG, "Vilken flagga har Peru?", 1, 0, 1L)
        assertEquals(Subject.GEOGRAPHY, flag.subject)
        val math = MathErrorLog("2", "p", MathProblemType.ADDITION, "Vad blir 1 + 1?", 1, 0, 1L)
        assertEquals(Subject.MATH, math.subject)
    }

    @Test
    fun afterPracticeRun_updatesOnlyTheSubjectsOwnCounters() {
        val start = DailyActivityRecord("p", "2026-12-06")

        val math = start.afterPracticeRun(Subject.MATH, 8)
        assertEquals(1, math.mathTasksCompleted)
        assertEquals(8, math.mathProblemsCompleted)
        assertEquals(0, math.englishTasksCompleted)

        val english = start.afterPracticeRun(Subject.ENGLISH, 8)
        assertEquals(1, english.englishTasksCompleted)
        assertEquals(0, english.mathTasksCompleted)
        assertEquals(0, english.mathProblemsCompleted)

        val geography = start.afterPracticeRun(Subject.GEOGRAPHY, 8)
        assertEquals(1, geography.geographyTasksCompleted)
        assertEquals(0, geography.mathTasksCompleted)

        // Swedish bonus cloze runs through the math screen but counts as a reading task.
        val swedish = start.afterPracticeRun(Subject.SWEDISH, 8)
        assertEquals(1, swedish.readingTasksCompleted)
        assertEquals(0, swedish.mathTasksCompleted)
        assertEquals(0, swedish.mathProblemsCompleted)
        assertEquals(0, swedish.readingSecondsCompleted)
    }
}
