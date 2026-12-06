package se.lixo.app.verify

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.local.ProfileStore
import se.lixo.app.data.remote.fake.FakeFriendCloud
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.GeographyCountries
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.parent.MilestoneKind
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createAndroidProfileStore
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.FakeCloudGateway
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.screens.parent.ParentGateAndDashboardScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies doc/plans/087: the redesigned progress part of the real [ParentGateAndDashboardScreen]
 * (Översikt | Ämnen | Utveckling) against a real [LixoRepository] on a Room DB, and that a mistake made in a
 * real flag challenge lands under Geografi (never Matematik).
 */
class ParentProgressDashboardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var outDir: File
    private lateinit var ctx: Context

    companion object {
        private const val TEST_DB = "lixo_test_087.db"
        private const val ELLA = "profile_ella_087"
        private const val TODAY_ISO = "2026-12-06"
        private const val MATH_PROMPT = "Vad blir 5 + 7?"
        private const val FLAG_PROMPT = "Vilken flagga har Peru?"
        private const val MAP_PROMPT = "Klicka på Peru på kartan!"
        private const val ENGLISH_TITLE = "Vad betyder ordet \"dog\"?"
        private const val ENGLISH_PROMPT = "$ENGLISH_TITLE\n(I have a dog.)"
    }

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ctx = instrumentation.targetContext
        AndroidPlatformContext.init(ctx)
        try {
            instrumentation.uiAutomation.executeShellCommand("appops set ${ctx.packageName} MANAGE_EXTERNAL_STORAGE allow")
        } catch (_: Throwable) {
        }
        val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        outDir = File(baseDir, "lixo_screenshots").apply { mkdirs() }
        ctx.deleteDatabase(TEST_DB)
    }

    @After
    fun tearDown() {
        ctx.deleteDatabase(TEST_DB)
    }

    private fun shot(name: String, prefix: String = "087") {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "${prefix}_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun openStore(): ProfileStore = createAndroidProfileStore(ctx, TEST_DB)

    private fun newRepo(uid: String) = LixoRepository(
        FakeCloudGateway(),
        friendCloud = FakeFriendCloud(uid),
        lexiconCache = null,
        isDebugBuild = false,
        profileStore = openStore(),
        content = TestContent.repository
    )

    private fun millis(date: LocalDate): Long = date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

    private fun day(
        iso: String,
        readingTasks: Int = 0,
        readingSeconds: Int = 0,
        words: Int = 0,
        wpmSum: Int = 0,
        wpmRuns: Int = 0,
        math: Int = 0,
        mathProblems: Int = 0,
        english: Int = 0,
        geography: Int = 0
    ) = DailyActivityRecord(
        profileId = ELLA,
        calendarDateIso = iso,
        readingSecondsCompleted = readingSeconds,
        readingTasksCompleted = readingTasks,
        mathProblemsCompleted = mathProblems,
        mathTasksCompleted = math,
        englishTasksCompleted = english,
        geographyTasksCompleted = geography,
        wordsReadCount = words,
        readingWpmSum = wpmSum,
        readingWpmRuns = wpmRuns
    )

    private fun seedProfileOnly() = runBlocking {
        val store = openStore()
        store.saveProfile(
            ChildProfile(
                id = ELLA,
                displayName = "Ella",
                tutorialCompleted = true,
                createdAtEpochMillis = millis(LocalDate(2026, 10, 5)),
                updatedAtEpochMillis = millis(LocalDate(2026, 10, 5))
            )
        )
        store.saveActiveProfileId(ELLA)
    }

    /** Eight weeks of activity ending 2026-12-06: reading speed 28 early, 41 in the last two weeks. */
    private fun seedFullHistory() = runBlocking {
        seedProfileOnly()
        val store = openStore()
        listOf(
            day("2026-10-12", readingTasks = 1, readingSeconds = 300, words = 100, wpmSum = 56, wpmRuns = 2),
            day("2026-10-13", readingTasks = 1, readingSeconds = 300, words = 100),
            // 7 consecutive active days.
            day("2026-11-20", readingTasks = 1, readingSeconds = 120, words = 60),
            day("2026-11-21", readingTasks = 1, readingSeconds = 120, words = 60, english = 1),
            day("2026-11-22", readingTasks = 1, readingSeconds = 120, words = 60, geography = 1),
            day("2026-11-23", readingTasks = 1, readingSeconds = 120, words = 60),
            day("2026-11-24", readingTasks = 1, readingSeconds = 120, words = 60, wpmSum = 82, wpmRuns = 2),
            day("2026-11-25", readingTasks = 1, readingSeconds = 120, words = 60),
            day("2026-11-26", readingTasks = 1, readingSeconds = 120, words = 60),
            day("2026-12-01", readingTasks = 1, readingSeconds = 120, words = 60, wpmSum = 82, wpmRuns = 2, math = 1, mathProblems = 8)
        ).forEach { store.saveDailyActivity(it) }

        // 15 open words, most frequent first (ord01 .. ord15) and one mastered word.
        (1..15).forEach { i ->
            val word = "ord" + i.toString().padStart(2, '0')
            store.saveStruggledWord(
                StruggledWordLog("sw_${ELLA}_$word", ELLA, word, "ord-$i", "level_1", 20 - i, 1_000L + i)
            )
        }
        store.saveStruggledWord(
            StruggledWordLog(
                "sw_${ELLA}_klart", ELLA, "klart", "klart", "level_1", 1, 500L,
                masteredAtEpochMillis = millis(LocalDate(2026, 11, 2))
            )
        )

        val mistakes = listOf(
            MathErrorLog("m1", ELLA, MathProblemType.ADDITION, MATH_PROMPT, 1, 0, 10L, Subject.MATH),
            MathErrorLog("m2", ELLA, MathProblemType.ADDITION, MATH_PROMPT, 2, 1, 20L, Subject.MATH),
            MathErrorLog("g1", ELLA, MathProblemType.FLAG, FLAG_PROMPT, 1, 0, 30L, Subject.GEOGRAPHY),
            MathErrorLog("g2", ELLA, MathProblemType.MAP, MAP_PROMPT, 1, 0, 40L, Subject.GEOGRAPHY),
            MathErrorLog("e1", ELLA, MathProblemType.WORD_PROBLEM, ENGLISH_PROMPT, 1, 0, 50L, Subject.ENGLISH),
            MathErrorLog(
                "m3", ELLA, MathProblemType.ADDITION, "Vad blir 9 + 6?", 1, 0, 60L, Subject.MATH,
                masteredAtEpochMillis = millis(LocalDate(2026, 11, 20))
            )
        )
        mistakes.forEach { store.saveMathError(it) }

        listOf("level_1" to 3, "level_2" to 2, "level_161" to 1).forEachIndexed { i, (id, stars) ->
            store.saveLevelProgress(LevelProgress(ELLA, id, i + 1, stars, true, 30, 40))
        }
    }

    @Composable
    private fun DashboardHost(
        repo: LixoRepository,
        onDeleteProfile: ((String) -> Boolean)? = null
    ) {
        val profiles by repo.profiles.collectAsState()
        val activeProfileId by repo.activeProfileId.collectAsState()
        val content by repo.content.active.collectAsState()
        val levels by repo.levels.collectAsState()
        val levelProgressByProfile by repo.levelProgressByProfile.collectAsState()
        val friendsByProfile by repo.friendsByProfile.collectAsState()
        val dailyActivityByProfile by repo.dailyActivityByProfile.collectAsState()
        val struggledWordsByProfile by repo.struggledWordsByProfile.collectAsState()
        val mathErrorsByProfile by repo.mathErrorsByProfile.collectAsState()
        val privacySettings by repo.privacySettings.collectAsState()
        val activeProfile = profiles.find { it.id == activeProfileId } ?: profiles.firstOrNull()

        if (activeProfile == null) return

        LixoTheme {
            ParentGateAndDashboardScreen(
                profiles = profiles,
                activeProfile = activeProfile,
                content = content,
                dailyActivity = dailyActivityByProfile[activeProfile.id].orEmpty(),
                struggledWords = struggledWordsByProfile[activeProfile.id].orEmpty(),
                mathErrors = mathErrorsByProfile[activeProfile.id].orEmpty(),
                friends = friendsByProfile[activeProfile.id].orEmpty(),
                privacySettings = privacySettings,
                mathEngine = MathEngine(),
                onSelectProfile = { repo.selectProfile(it.id) },
                onUpdateProfileGoalsAndSettings = { repo.updateProfile(it) },
                onRemoveFriend = { repo.removeFriend(it) },
                onConnectOptionalEmailAccount = { _, _ -> Result.failure(UnsupportedOperationException()) },
                onSwitchToLocalOnly = {},
                onDeleteCloudAccount = { Result.failure(UnsupportedOperationException()) },
                onToggleCrashlyticsConsent = {},
                onDeleteProfile = onDeleteProfile,
                levels = levels,
                levelProgress = levelProgressByProfile[activeProfile.id].orEmpty(),
                todayIso = TODAY_ISO
            )
        }
    }

    private fun unlockGate() {
        val answer = MathEngine().generateParentGateChallenge(7).second.toString()
        compose.onNodeWithText(LixoStrings.PARENT_GATE_INPUT_LABEL).performTextInput(answer)
        compose.onNodeWithText(LixoStrings.PARENT_GATE_OPEN_BTN).performClick()
        compose.waitForIdle()
    }

    private fun hasText(text: String): Boolean =
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun assertText(text: String) = assertTrue("Expected text: $text", hasText(text))

    private fun assertNoText(text: String) = assertFalse("Unexpected text: $text", hasText(text))

    private fun clickTag(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun clickText(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openProgress() {
        clickTag("parent_open_progress_btn")
    }

    private fun startDashboard(
        uid: String,
        onDeleteProfile: ((String) -> Boolean)? = null
    ): LixoRepository {
        val repo = newRepo(uid)
        compose.waitUntil(5_000) { repo.profilesLoaded.value }
        compose.setContent { DashboardHost(repo, onDeleteProfile = onDeleteProfile) }
        compose.waitForIdle()
        unlockGate()
        return repo
    }

    @Test
    fun settings_cardOrder_nameAtTop_dailyGoalsAtBottom_deleteFurthestDown() {
        seedFullHistory()
        startDashboard("uid_092_order", onDeleteProfile = { true })

        shot("parent_top", prefix = "092")

        val nameCard = compose.onNodeWithTag("parent_name_card").getUnclippedBoundsInRoot()
        val progressCard = compose.onNodeWithTag("parent_open_progress_card").getUnclippedBoundsInRoot()
        val gdprTitle = compose.onNodeWithText(LixoStrings.PARENT_GDPR_TITLE).getUnclippedBoundsInRoot()
        val dailyGoalsCard = compose.onNodeWithTag("parent_daily_goals_card").getUnclippedBoundsInRoot()
        val deleteCard = compose.onNodeWithTag("parent_delete_profile_card").getUnclippedBoundsInRoot()

        assertTrue("Expected nameCard.top (${nameCard.top}) < progressCard.top (${progressCard.top})", nameCard.top < progressCard.top)
        assertTrue("Expected progressCard.top (${progressCard.top}) < gdprTitle.top (${gdprTitle.top})", progressCard.top < gdprTitle.top)
        assertTrue("Expected gdprTitle.top (${gdprTitle.top}) < dailyGoalsCard.top (${dailyGoalsCard.top})", gdprTitle.top < dailyGoalsCard.top)
        assertTrue("Expected dailyGoalsCard.top (${dailyGoalsCard.top}) < deleteCard.top (${deleteCard.top})", dailyGoalsCard.top < deleteCard.top)

        compose.onNodeWithTag("parent_delete_profile_card").performScrollTo()
        shot("parent_bottom", prefix = "092")
    }

    @Test
    fun settings_showsProgressEntryNotInlineProgress_andBackReturnsUnlocked() {
        seedFullHistory()
        startDashboard("uid_091_split")

        compose.onNodeWithTag("parent_open_progress_btn")
            .performScrollTo()
            .assertExists()
            .assertTextEquals(LixoStrings.PARENT_OPEN_PROGRESS_BTN)
        assertText(LixoStrings.PARENT_DAILY_GOALS_TITLE)
        compose.onNodeWithTag("parent_progress_tab_overview").assertDoesNotExist()
        compose.onNodeWithTag("parent_subject_row_swedish").assertDoesNotExist()
        shot("settings_clean", prefix = "091")

        openProgress()
        assertText(LixoStrings.parentProgressScreenTitle("Ella"))
        compose.onNodeWithTag("parent_progress_tab_overview").assertExists()
        assertNoText(LixoStrings.PARENT_DAILY_GOALS_TITLE)
        assertNoText(LixoStrings.PARENT_BACKUP_TITLE)
        shot("progress_screen", prefix = "091")

        clickTag("parent_progress_back")
        compose.onNodeWithTag("parent_open_progress_btn").performScrollTo().assertExists()
        assertText(LixoStrings.PARENT_DAILY_GOALS_TITLE)
        assertNoText(LixoStrings.PARENT_GATE_TITLE)
    }

    @Test
    fun overview_showsAllFourSubjectsAndTiles() {
        seedFullHistory()
        startDashboard("uid_087_overview")
        openProgress()

        listOf("swedish", "math", "english", "geography").forEach {
            compose.onNodeWithTag("parent_subject_row_$it").performScrollTo().assertExists()
        }
        listOf("Svenska", "Matematik", "Engelska", "Geografi").forEach { assertText(it) }
        assertText(LixoStrings.PARENT_TILE_ACTIVE_DAYS)
        assertText(LixoStrings.PARENT_TILE_LEVELS)
        assertText(LixoStrings.parentOpenPracticeBadge(15))
        assertNoText("Matteutmaningar (sparas enbart lokalt)")
        assertNoText("Ord att öva på (sparas enbart lokalt)")
        shot("overview")
    }

    @Test
    fun subjects_geographyAndEnglishNotUnderMath() {
        seedFullHistory()
        startDashboard("uid_087_subjects")
        openProgress()

        clickTag("parent_subject_row_math")
        assertText(MATH_PROMPT)
        assertNoText(FLAG_PROMPT)
        assertNoText(MAP_PROMPT)
        assertNoText(ENGLISH_TITLE)
        shot("subject_math")

        clickTag("parent_subject_chip_geography")
        assertText(FLAG_PROMPT)
        assertText(MAP_PROMPT)
        assertText("Flaggor")
        assertText("Kartan")
        clickText("Kartan")
        assertText(MAP_PROMPT)
        assertNoText(FLAG_PROMPT)
        shot("subject_geography")

        clickTag("parent_subject_chip_english")
        assertText(ENGLISH_TITLE)
        assertNoText(MAP_PROMPT)
    }

    @Test
    fun subjects_paginationAndMastered() {
        seedFullHistory()
        startDashboard("uid_087_pagination")
        openProgress()

        clickTag("parent_progress_tab_subjects")
        clickTag("parent_subject_chip_swedish")
        (1..5).forEach { assertText("ord" + it.toString().padStart(2, '0')) }
        assertNoText("ord06")
        assertNoText("ord15")

        compose.onNodeWithTag("parent_practice_show_more").performScrollTo()
            .assertTextEquals(LixoStrings.parentShowMore(10))
        clickTag("parent_practice_show_more")
        (1..15).forEach { assertText("ord" + it.toString().padStart(2, '0')) }
        compose.onAllNodesWithText(LixoStrings.parentShowMore(10), useUnmergedTree = true)
            .fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }

        clickTag("parent_mastered_toggle")
        assertText("klart")
        compose.onAllNodesWithText("Sitter sedan", substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        shot("subject_swedish")
    }

    @Test
    fun growth_showsWeeksWpmAndMilestones() {
        seedFullHistory()
        startDashboard("uid_087_growth")
        openProgress()

        clickTag("parent_progress_tab_growth")
        compose.onNodeWithTag("parent_timeline_weeks").performScrollTo().assertExists()
        (0..7).forEach { compose.onNodeWithTag("parent_week_bar_$it").assertExists() }
        assertText(LixoStrings.parentWpmGrowth(28, 41))
        assertText(LixoStrings.parentGrowthTitle("Ella"))

        listOf(
            LixoStrings.milestoneText(MilestoneKind.STREAK, 7),
            LixoStrings.milestoneText(MilestoneKind.WORDS_MASTERED, 1),
            LixoStrings.milestoneText(MilestoneKind.STARTED, 0)
        ).forEach { text ->
            var guard = 0
            while (!hasText(text) && guard++ < 10) {
                if (compose.onAllNodesWithTag("parent_milestones_show_more").fetchSemanticsNodes().isEmpty()) break
                clickTag("parent_milestones_show_more")
            }
            assertText(text)
        }
        shot("growth")
    }

    @Test
    fun flagMistake_fromRealFlagChallenge_landsUnderGeography() {
        seedProfileOnly()
        val repo = newRepo("uid_087_flag")
        compose.waitUntil(5_000) { repo.profilesLoaded.value }
        val level = repo.levels.value.first { it.id == "level_161" }
        val task = repo.tasksById.value.getValue(level.taskId)
        val q0 = task.flagQuestions[0]
        val name = GeographyCountries.byIso(q0.countryIso2).nameSv
        val prompt = "Vilken flagga har $name?"

        var showDashboard by mutableStateOf(false)
        compose.setContent {
            if (!showDashboard) {
                val content = repo.content.active.value
                LixoTheme {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        MathActivityScreen(
                            level = level,
                            task = task,
                            mathEngine = remember { MathEngine() },
                            ttsEngine = createPlatformTextToSpeechEngine(),
                            showSwedishTtsButtons = false,
                            // The same lambdas LixoApp uses.
                            onLogMathError = { t, p, w, h ->
                                repo.logMathError(ELLA, t, p, w, h, subject = level.subject)
                            },
                            onSolvedFirstTry = { _, p -> repo.markPracticeSolvedFirstTry(ELLA, level.subject, p) },
                            onFinishMathSession = { _, _ -> error("Not used in this test") },
                            content = content,
                            onEquipItem = {},
                            onSelectAvatar = {},
                            onCloseToMap = {},
                            choiceSeed = 87L
                        )
                    }
                }
            } else {
                DashboardHost(repo)
            }
        }
        compose.onNodeWithText(prompt).assertExists()

        // Wrong first, then right: the mistake is logged when the correct answer is picked.
        compose.onNodeWithTag("flag_choice_${q0.distractorIso2[0]}").performScrollTo().performClick()
        compose.onNodeWithTag("flag_choice_${q0.countryIso2}").performScrollTo().performClick()
        compose.waitForIdle()

        compose.waitUntil(5_000) {
            runBlocking { openStore().loadMathErrors().any { it.subject == Subject.GEOGRAPHY } }
        }
        assertEquals(Subject.GEOGRAPHY, repo.mathErrorsByProfile.value.getValue(ELLA).single().subject)

        compose.runOnIdle { showDashboard = true }
        compose.waitForIdle()
        unlockGate()
        openProgress()

        clickTag("parent_progress_tab_subjects")
        clickTag("parent_subject_chip_geography")
        assertText(prompt)
        clickTag("parent_subject_chip_math")
        assertNoText(prompt)
        shot("flag_mistake_under_geography")
    }
}
