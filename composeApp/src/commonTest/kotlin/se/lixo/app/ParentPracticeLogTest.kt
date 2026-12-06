package se.lixo.app

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import se.lixo.app.data.local.ProfileStore
import se.lixo.app.data.remote.FirebaseSyncService
import se.lixo.app.data.repository.ContentRepository
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.SampleContentPack
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.parent.ParentProgressCalculator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** doc/plans/087: practice mistake subject tagging and "sitter nu" mastery in the repository. */
class ParentPracticeLogTest {

    private val id = "profile_ella_087"
    private val flagPrompt = "Vilken flagga har Peru?"

    private suspend fun repo(store: ProfileStore): LixoRepository {
        val repo = LixoRepository(
            FirebaseSyncService(),
            lexiconCache = null,
            isDebugBuild = false,
            profileStore = store,
            content = ContentRepository(SampleContentPack.activeContent())
        )
        repo.profilesLoaded.first { it }
        return repo
    }

    private fun seededStore(): FakeProfileStore {
        val store = FakeProfileStore()
        store.seed(ChildProfile(id = id, displayName = "Ella", tutorialCompleted = true, createdAtEpochMillis = 1L, updatedAtEpochMillis = 1L))
        store.activeId = id
        return store
    }

    @Test
    fun logMathError_storesSubject_andPersists() = runTest {
        val store = seededStore()
        val repo = repo(store)

        repo.logMathError(id, MathProblemType.FLAG, flagPrompt, 1, 0, subject = Subject.GEOGRAPHY)
        repo.awaitPendingProfileWrites()

        assertEquals(Subject.GEOGRAPHY, repo.mathErrorsByProfile.value[id].orEmpty().single().subject)
        assertEquals(Subject.GEOGRAPHY, store.mathErrors.values.single().subject)
    }

    @Test
    fun markPracticeSolvedFirstTry_mastersOnlySameSubjectAndPrompt() = runTest {
        val store = seededStore()
        val repo = repo(store)
        repo.logMathError(id, MathProblemType.FLAG, flagPrompt, 1, 0, subject = Subject.GEOGRAPHY)
        // Same prompt text but another subject, and another prompt in the same subject, must stay open.
        repo.logMathError(id, MathProblemType.ADDITION, flagPrompt, 1, 0, subject = Subject.MATH)
        repo.logMathError(id, MathProblemType.FLAG, "Vilken flagga har Chile?", 1, 0, subject = Subject.GEOGRAPHY)
        repo.awaitPendingProfileWrites()

        repo.markPracticeSolvedFirstTry(id, Subject.GEOGRAPHY, flagPrompt)
        repo.awaitPendingProfileWrites()

        val rows = repo.mathErrorsByProfile.value[id].orEmpty()
        assertEquals(3, rows.size)
        assertEquals(1, rows.count { it.masteredAtEpochMillis != null })
        val mastered = rows.filter { it.masteredAtEpochMillis != null }
        assertTrue(mastered.all { it.subject == Subject.GEOGRAPHY && it.problemPrompt == flagPrompt })
        assertNull(rows.first { it.subject == Subject.MATH }.masteredAtEpochMillis)
        assertNull(rows.first { it.problemPrompt == "Vilken flagga har Chile?" }.masteredAtEpochMillis)
        assertTrue(store.mathErrors.values.none { it.masteredAtEpochMillis != null && it.subject != Subject.GEOGRAPHY })
    }

    @Test
    fun markPracticeSolvedFirstTry_persistsMasteryAndIsNoOpWithoutMatch() = runTest {
        val store = seededStore()
        val repo = repo(store)
        repo.logMathError(id, MathProblemType.FLAG, flagPrompt, 1, 0, subject = Subject.GEOGRAPHY)
        repo.awaitPendingProfileWrites()

        repo.markPracticeSolvedFirstTry(id, Subject.MATH, flagPrompt) // other subject: no-op
        repo.awaitPendingProfileWrites()
        assertNull(store.mathErrors.values.single().masteredAtEpochMillis)

        repo.markPracticeSolvedFirstTry(id, Subject.GEOGRAPHY, flagPrompt)
        repo.awaitPendingProfileWrites()
        assertNotNull(store.mathErrors.values.single().masteredAtEpochMillis)
    }

    @Test
    fun relogAfterMastery_reopensGroup() = runTest {
        val store = seededStore()
        val repo = repo(store)
        repo.logMathError(id, MathProblemType.FLAG, flagPrompt, 1, 0, subject = Subject.GEOGRAPHY)
        repo.markPracticeSolvedFirstTry(id, Subject.GEOGRAPHY, flagPrompt)
        // The child gets it wrong again later: the new row is not mastered, so the group is open again.
        repo.logMathError(id, MathProblemType.FLAG, flagPrompt, 2, 1, subject = Subject.GEOGRAPHY)
        repo.awaitPendingProfileWrites()

        val insights = ParentProgressCalculator.build(
            profile = repo.profiles.value.single(),
            dailyActivity = emptyList(),
            struggledWords = emptyList(),
            mistakes = repo.mathErrorsByProfile.value[id].orEmpty(),
            levels = emptyList(),
            levelProgress = emptyMap(),
            today = LocalDate(2026, 12, 6),
            timeZone = TimeZone.UTC
        )
        val geography = insights.subjects.first { it.subject == Subject.GEOGRAPHY }
        assertEquals(1, geography.openPractice.size)
        assertTrue(geography.masteredPractice.isEmpty())
    }

    @Test
    fun recordFluentWords_mastersAfterTwoSessions() = runTest {
        val store = seededStore()
        val repo = repo(store)
        repo.logStruggledWord(id, "djungel", "level_1")
        repo.awaitPendingProfileWrites()

        repo.recordFluentWords(id, setOf("djungel", "katten"))
        repo.awaitPendingProfileWrites()
        var word = repo.struggledWordsByProfile.value[id].orEmpty().single()
        assertEquals(1, word.cleanReadCount)
        assertNull(word.masteredAtEpochMillis)
        assertEquals(1, store.struggledWords.values.single().cleanReadCount)

        assertEquals(2, BalanceConfig.PARENT_WORD_MASTERY_CLEAN_READS)
        repo.recordFluentWords(id, setOf("djungel"))
        repo.awaitPendingProfileWrites()
        word = repo.struggledWordsByProfile.value[id].orEmpty().single()
        assertEquals(2, word.cleanReadCount)
        assertNotNull(word.masteredAtEpochMillis)
        assertNotNull(store.struggledWords.values.single().masteredAtEpochMillis)

        // Already mastered: further fluent reads change nothing.
        repo.recordFluentWords(id, setOf("djungel"))
        assertEquals(2, repo.struggledWordsByProfile.value[id].orEmpty().single().cleanReadCount)
    }

    @Test
    fun struggleAgain_resetsCleanReadsAndMastery() = runTest {
        val store = seededStore()
        val repo = repo(store)
        repo.logStruggledWord(id, "djungel", "level_1")
        repo.recordFluentWords(id, setOf("djungel"))
        repo.recordFluentWords(id, setOf("djungel"))
        assertNotNull(repo.struggledWordsByProfile.value[id].orEmpty().single().masteredAtEpochMillis)

        repo.logStruggledWord(id, "djungel", "level_1")
        repo.awaitPendingProfileWrites()

        val word: StruggledWordLog = repo.struggledWordsByProfile.value[id].orEmpty().single()
        assertEquals(2, word.encounterCount)
        assertEquals(0, word.cleanReadCount)
        assertNull(word.masteredAtEpochMillis)
        assertNull(store.struggledWords.values.single().masteredAtEpochMillis)
    }

    @Test
    fun logStruggledWord_setsFirstEncounteredOnce() = runTest {
        val store = seededStore()
        val repo = repo(store)
        repo.logStruggledWord(id, "djungel", "level_1")
        val first = repo.struggledWordsByProfile.value[id].orEmpty().single()
        assertTrue(first.firstEncounteredEpochMillis > 0L)
        assertEquals(first.lastEncounteredEpochMillis, first.firstEncounteredEpochMillis)

        repo.logStruggledWord(id, "djungel", "level_2")
        repo.awaitPendingProfileWrites()
        val second = repo.struggledWordsByProfile.value[id].orEmpty().single()
        assertEquals(first.firstEncounteredEpochMillis, second.firstEncounteredEpochMillis)
        assertTrue(second.lastEncounteredEpochMillis >= second.firstEncounteredEpochMillis)
        assertEquals(first.firstEncounteredEpochMillis, store.struggledWords.values.single().firstEncounteredEpochMillis)
    }
}
