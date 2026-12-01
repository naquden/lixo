package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import se.lixo.app.ui.components.reading.StoryWordText
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.engine.LevelCompletionOutcome
import se.lixo.app.domain.engine.StoryWordToken
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.ReadingMode
import se.lixo.app.domain.model.Subject
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.RecognizedSpeechToken
import se.lixo.app.platform.SpeechRecognitionEngine
import se.lixo.app.platform.SttEngineState
import se.lixo.app.platform.SttProviderRank
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.screens.onboarding.ProfileSelectAndTutorialScreen
import se.lixo.app.ui.screens.reading.ReadingActivityScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies plan 076 (doc/plans/076-reading-text-reflow-on-highlight.md): the story text never moves
 * while reading. Every word chip keeps the same position (relative to the first word, so scrolling
 * the page does not matter) and size whatever its state, the stuck word's syllables are shown in an
 * overlay bubble, and "." / "," are enlarged without changing the chip height.
 */
class ReadingWordLayoutStableTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var outDir: File

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        AndroidPlatformContext.init(ctx)
        try {
            instrumentation.uiAutomation.executeShellCommand("appops set ${ctx.packageName} MANAGE_EXTERNAL_STORAGE allow")
            instrumentation.uiAutomation.executeShellCommand("appops set ${instrumentation.context.packageName} MANAGE_EXTERNAL_STORAGE allow")
        } catch (_: Throwable) {}
        val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        outDir = File(baseDir, "lixo_screenshots").apply { mkdirs() }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private class SilentSttEngine : SpeechRecognitionEngine {
        val tokens = MutableSharedFlow<List<RecognizedSpeechToken>>(extraBufferCapacity = 8)
        override val recognizedTokens: SharedFlow<List<RecognizedSpeechToken>> = tokens
        override val state: StateFlow<SttEngineState> = MutableStateFlow(SttEngineState.IDLE)
        override val lastLatencyMillis: StateFlow<Long> = MutableStateFlow(0L)
        override val activeProvider: SttProviderRank = SttProviderRank.SIMULATED_DETERMINISTIC

        override suspend fun requestMicrophonePermission(): Boolean = true
        override suspend fun startListening(languageIso: String, expectedWords: List<String>) {}
        override suspend fun stopListening() {}

        override suspend fun emitSimulatedWords(words: List<String>, confidence: Float) {
            tokens.emit(words.map { RecognizedSpeechToken(it, it, confidence, 0L) })
        }
    }

    private class Fixture(
        val repo: LixoRepository,
        val level: CampaignLevel,
        val task: HomeworkTask,
        val words: List<StoryWordToken>
    )

    private fun fixtureFor(repo: LixoRepository, level: CampaignLevel): Fixture {
        val task = repo.tasksById.value.getValue(level.taskId)
        val words = ForcedAlignmentEngine()
            .startSession(task.textContent ?: "", ReadingMode.AI_LISTENING, false)
            .words
        return Fixture(repo, level, task, words)
    }

    private fun fixture(): Fixture {
        val repo = DummyData.populatedRepository()
        return fixtureFor(repo, repo.levels.value.first { it.id == "level_1" })
    }

    private fun setReading(f: Fixture, stt: SilentSttEngine) {
        val repo = f.repo
        val level = f.level
        compose.setContent {
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    ReadingActivityScreen(
                        level = level,
                        task = f.task,
                        alignmentEngine = remember { ForcedAlignmentEngine() },
                        sttEngine = stt,
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = true,
                        lookupDictionary = { repo.lookupDictionaryWord(it) },
                        onFinishReadingSession = { score, _ ->
                            LevelCompletionOutcome(
                                updatedProfile = repo.profiles.value.first(),
                                updatedLevelProgress = LevelProgress(
                                    profileId = repo.profiles.value.first().id,
                                    levelId = level.id,
                                    levelOrder = level.order,
                                    starsEarned = score.starsEarned,
                                    completedInAiMode = true,
                                    bestTimeSeconds = 0,
                                    bestWpm = score.achievedWpm,
                                    completedTimedChallenge = false,
                                    timesCompleted = 1,
                                    updatedAtEpochMillis = 0L
                                ),
                                netNewStarsAwarded = 0,
                                newlyUnlockedAvatarIds = emptyList(),
                                newlyUnlockedRewards = emptyList(),
                                giftOutcome = null,
                                streakIncrementedToday = false
                            )
                        },
                        content = repo.content.active.value,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {}
                    )
                }
            }
        }
    }

    private fun startAiSession() {
        compose.onNodeWithText("STARTA LÄSNING").performScrollTo()
        compose.onNodeWithText("STARTA LÄSNING").performClick()
        compose.waitForIdle()
    }

    private fun emit(stt: SilentSttEngine, tokens: List<RecognizedSpeechToken>) {
        compose.runOnIdle { assertTrue(stt.tokens.tryEmit(tokens)) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun emitWord(stt: SilentSttEngine, word: StoryWordToken) =
        emit(stt, listOf(RecognizedSpeechToken(word.displayText, word.normalizedText, 0.96f, 0L)))

    /** Left/top relative to word 0 (so page scrolling is irrelevant), plus width and height, in dp. */
    private data class WordBox(val left: Float, val top: Float, val width: Float, val height: Float)

    private fun snapshot(wordCount: Int): List<WordBox> {
        val origin = compose.onNodeWithTag("reading_word_0").getBoundsInRoot()
        return (0 until wordCount).map { idx ->
            val b = compose.onNodeWithTag("reading_word_$idx").getBoundsInRoot()
            WordBox(
                left = b.left.value - origin.left.value,
                top = b.top.value - origin.top.value,
                width = b.right.value - b.left.value,
                height = b.bottom.value - b.top.value
            )
        }
    }

    private fun assertSameLayout(before: List<WordBox>, after: List<WordBox>, step: String) {
        assertEquals(before.size, after.size)
        before.indices.forEach { i ->
            val a = before[i]
            val b = after[i]
            assertTrue(
                "word $i moved or resized at '$step': before=$a after=$b",
                abs(a.left - b.left) <= TOLERANCE_DP &&
                    abs(a.top - b.top) <= TOLERANCE_DP &&
                    abs(a.width - b.width) <= TOLERANCE_DP &&
                    abs(a.height - b.height) <= TOLERANCE_DP
            )
        }
    }

    @Test
    fun highlightMove_keepsWordBoundsAndLineBreaks() {
        val f = fixture()
        val stt = SilentSttEngine()
        setReading(f, stt)
        startAiSession()

        val n = f.words.size
        val initial = snapshot(n)

        // Misheard first word, then the child skips on: "Lixo" turns yellow (with the mic icon).
        emit(stt, listOf(RecognizedSpeechToken("lxq", "lxq", 0.96f, 0L)))
        assertSameLayout(initial, snapshot(n), "misheard first word")

        // Move the highlight word by word (word 0 stays skipped/yellow), but stop before the last word.
        for (word in f.words.subList(1, n - 1)) {
            emitWord(stt, word)
            assertSameLayout(initial, snapshot(n), "after '${word.displayText}'")
        }
        shot("076_highlight_stable")

        // Last word missed: the "Jag har läst klart" fallback shows and leads to the yellow-words card.
        compose.onNodeWithText(LixoStrings.READING_LAST_WORD_MISSED_BTN).performScrollTo().assertExists()
        assertSameLayout(initial, snapshot(n), "finish button shown")
        compose.onNodeWithText(LixoStrings.READING_LAST_WORD_MISSED_BTN).performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithText(LixoStrings.READING_READ_YELLOW_WORDS).performScrollTo().assertExists()
        assertSameLayout(initial, snapshot(n), "yellow words card shown")
    }

    @Test
    fun stuckWord_showsSyllableBubble_withoutReflow() {
        val f = fixture()
        val stt = SilentSttEngine()
        setReading(f, stt)
        startAiSession()

        val n = f.words.size
        val stuckIdx = f.words.indexOfFirst { w ->
            w.index > 0 && f.repo.lookupDictionaryWord(w.normalizedText).syllables != w.displayText
        }
        assertTrue("level_1 must contain a word whose syllables differ from the word", stuckIdx > 0)
        val syllables = f.repo.lookupDictionaryWord(f.words[stuckIdx].normalizedText).syllables

        for (word in f.words.subList(0, stuckIdx)) emitWord(stt, word)
        val before = snapshot(n)
        compose.onNodeWithTag("reading_syllable_bubble").assertDoesNotExist()

        compose.mainClock.advanceTimeBy(BalanceConfig.STUCK_WORD_PROMPT_DELAY_MS + 500)
        compose.waitForIdle()

        compose.onNodeWithTag("reading_syllable_bubble").assertExists().assertTextEquals(syllables)
        compose.onNodeWithTag("reading_word_$stuckIdx").assertTextEquals(f.words[stuckIdx].displayText)
        val bubble = compose.onNodeWithTag("reading_syllable_bubble").getBoundsInRoot()
        val stuckWord = compose.onNodeWithTag("reading_word_$stuckIdx").getBoundsInRoot()
        assertTrue("bubble $bubble must sit above the stuck word $stuckWord", bubble.bottom <= stuckWord.top)
        val bubbleCentre = (bubble.left.value + bubble.right.value) / 2
        val wordCentre = (stuckWord.left.value + stuckWord.right.value) / 2
        assertTrue("bubble must be centred over the stuck word", abs(bubbleCentre - wordCentre) <= 1f)
        assertSameLayout(before, snapshot(n), "stuck syllable bubble shown")
        shot("076_stuck_syllable_bubble")
    }

    @Test
    fun pauseMarks_enlarged_withoutChangingChipHeight() {
        val repo = DummyData.populatedRepository()
        // level_1 has no comma, so use the first Swedish reading level that has both ending marks.
        val f = repo.levels.value
            .filter { it.subject == Subject.SWEDISH }
            .sortedBy { it.order }
            .map { fixtureFor(repo, it) }
            .first { fx ->
                fx.words.any { it.displayText.endsWith(",") } && fx.words.any { it.displayText.endsWith(".") }
            }
        fun uniqueIdx(suffix: String): Int = f.words.first { w ->
            w.displayText.endsWith(suffix) && f.words.count { it.displayText == w.displayText } == 1
        }.index
        val periodIdx = uniqueIdx(".")
        val commaIdx = uniqueIdx(",")
        val plainIdx = f.words.first { w ->
            w.displayText.all { it.isLetter() } && f.words.count { it.displayText == w.displayText } == 1
        }.index

        val stt = SilentSttEngine()
        setReading(f, stt)
        startAiSession()

        compose.onNodeWithText(f.words[periodIdx].displayText).assertExists()
        compose.onNodeWithText(f.words[commaIdx].displayText).assertExists()

        val n = f.words.size
        val initial = snapshot(n)
        val plainHeight = initial[plainIdx].height
        assertTrue(
            "'.' word height ${initial[periodIdx].height} must equal plain word height $plainHeight",
            abs(initial[periodIdx].height - plainHeight) <= TOLERANCE_DP
        )
        assertTrue(
            "',' word height ${initial[commaIdx].height} must equal plain word height $plainHeight",
            abs(initial[commaIdx].height - plainHeight) <= TOLERANCE_DP
        )

        // Walk the highlight through both marked words (and one beyond): nothing may move.
        val lastStep = minOf(n - 2, maxOf(periodIdx, commaIdx) + 1)
        for (word in f.words.subList(0, lastStep + 1)) {
            emitWord(stt, word)
            assertSameLayout(initial, snapshot(n), "after '${word.displayText}'")
        }
        shot("076_pause_marks")
    }

    /** Lowest and highest dark pixel rows within columns [x0, x1) of [bmp], or null when there is no ink. */
    private fun inkRows(bmp: Bitmap, x0: Int, x1: Int): Pair<Int, Int>? {
        var top = Int.MAX_VALUE
        var bottom = -1
        for (y in 0 until bmp.height) {
            for (x in x0 until minOf(x1, bmp.width)) {
                val p = bmp.getPixel(x, y)
                val lum = (android.graphics.Color.red(p) + android.graphics.Color.green(p) + android.graphics.Color.blue(p)) / 3
                if (lum < 128) {
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                    break
                }
            }
        }
        return if (bottom < 0) null else top to bottom
    }

    /** Number of columns in [x0, x1) containing at least one dark pixel (a rough width of the ink). */
    private fun inkColumns(bmp: Bitmap, x0: Int, x1: Int): Int =
        (x0 until minOf(x1, bmp.width)).count { x ->
            (0 until bmp.height).any { y ->
                val p = bmp.getPixel(x, y)
                (android.graphics.Color.red(p) + android.graphics.Color.green(p) + android.graphics.Color.blue(p)) / 3 < 128
            }
        }

    /**
     * Plan 080: the letters of a word ending in "." / "," sit on the same baseline (and top) as the
     * identical letters of a plain word, while the pause mark itself stays visibly larger.
     * Plain "hatt" is compared with "hatt." / "hatt," in a top-aligned row, so any vertical shift of
     * the letters shows up as a different ink top/bottom over the shared letter columns.
     */
    @Test
    fun pauseMarks_shareBaselineWithNeighbours() {
        compose.setContent {
            LixoTheme {
                Box(Modifier.background(Color.White).padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
                        StoryWordText("hatt", false, Color.Black, Modifier.testTag("w_plain"))
                        StoryWordText("hatt.", false, Color.Black, Modifier.testTag("w_period"))
                        StoryWordText("hatt,", false, Color.Black, Modifier.testTag("w_comma"))
                        StoryWordText("hatt.", true, Color.Black, Modifier.testTag("w_period_emph"))
                        // Reference: a plain 18sp "." to prove the mark in StoryWordText is larger.
                        Text(".", style = MaterialTheme.typography.titleLarge, color = Color.Black, modifier = Modifier.testTag("ref_dot"))
                    }
                }
            }
        }
        compose.waitForIdle()

        fun px(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot()
        fun bmp(tag: String) = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()

        val plainB = px("w_plain")
        val plainBmp = bmp("w_plain")
        val lettersW = plainBmp.width // letter columns shared by every "hatt…" variant
        val plainInk = inkRows(plainBmp, 0, lettersW)
        assertNotNull("plain word must draw ink", plainInk)
        plainInk!!

        for (tag in listOf("w_period", "w_comma", "w_period_emph")) {
            val b = px(tag)
            assertTrue(
                "$tag chip top ${b.top} must equal plain top ${plainB.top}",
                abs(b.top.value - plainB.top.value) <= TOLERANCE_DP
            )
            assertTrue(
                "$tag chip height ${b.bottom - b.top} must equal plain height ${plainB.bottom - plainB.top}",
                abs((b.bottom - b.top).value - (plainB.bottom - plainB.top).value) <= TOLERANCE_DP
            )
            val bm = bmp(tag)
            val ink = inkRows(bm, 0, lettersW)
            assertNotNull("$tag letters must draw ink", ink)
            // Letter ink bottom is the baseline (hatt has no descenders); allow 1 px for anti-aliasing / bold weight.
            assertTrue(
                "$tag letter baseline ${ink!!.second}px must match plain ${plainInk.second}px",
                abs(ink.second - plainInk.second) <= 1
            )
            assertTrue(
                "$tag letter top ${ink.first}px must match plain ${plainInk.first}px",
                abs(ink.first - plainInk.first) <= 1
            )
            // The mark lives to the right of the letters and is wider than a plain 18sp "." / ",".
            assertTrue("$tag must draw its pause mark", inkColumns(bm, lettersW, bm.width) > 0)
        }

        val refDotCols = inkColumns(bmp("ref_dot"), 0, bmp("ref_dot").width)
        val bigDotCols = inkColumns(bmp("w_period"), lettersW, bmp("w_period").width)
        assertTrue(
            "pause mark ink width ${bigDotCols}px must be larger than a plain 18sp '.' (${refDotCols}px)",
            bigDotCols > refDotCols
        )
        shot("080_pause_mark_baseline")
    }

    @Test
    fun tutorial_highlightMove_keepsWordBounds() {
        val stt = SilentSttEngine()
        val profile = ChildProfile(id = "p_tutorial", displayName = "Ella", tutorialCompleted = false)
        compose.setContent {
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    ProfileSelectAndTutorialScreen(
                        profiles = listOf(profile),
                        activeProfile = profile,
                        content = TestContent.active,
                        sttEngine = stt,
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = false,
                        onSelectProfile = {},
                        onCreateSiblingProfile = {},
                        startTutorialImmediately = true,
                        onEnterMap = {},
                        onTutorialCompleted = {}
                    )
                }
            }
        }

        compose.onNodeWithText(LixoStrings.TUTORIAL_ALLOW_MIC_BTN.uppercase()).performClick()
        compose.waitForIdle()
        compose.waitUntil(5_000) { stt.tokens.subscriptionCount.value > 0 }

        val words = ForcedAlignmentEngine().tokenizeStory(BalanceConfig.TUTORIAL_STORY_SV)
        assertNotNull(words.firstOrNull())
        val n = words.size
        val initial = snapshot(n)

        // Skip word 1 so a yellow word appears, then read everything else word by word.
        for (word in words.filter { it.index != 1 }) {
            emitWord(stt, word)
            assertSameLayout(initial, snapshot(n), "tutorial after '${word.displayText}'")
        }
        shot("076_tutorial_highlight_stable")
    }

    private companion object {
        const val TOLERANCE_DP = 0.5f
    }
}
