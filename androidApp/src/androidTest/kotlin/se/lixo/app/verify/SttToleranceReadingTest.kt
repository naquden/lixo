package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.engine.LevelCompletionOutcome
import se.lixo.app.domain.engine.ReadingScoreResult
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.RecognizedSpeechToken
import se.lixo.app.platform.SpeechRecognitionEngine
import se.lixo.app.platform.SttEngineState
import se.lixo.app.platform.SttProviderRank
import se.lixo.app.platform.SttUtteranceTracker
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.ui.screens.reading.ReadingIntroductionScreen
import se.lixo.app.ui.screens.reading.ReadingActivityScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies doc/plans/036-stt-false-struggled-words.md end-to-end on the real
 * [ReadingActivityScreen] / [ReadingIntroductionScreen], using an injectable fake STT engine
 * (modeled on [HeardWordPopupTest.SilentSttEngine]) that also records what was passed as
 * expected/upcoming words.
 */
class SttToleranceReadingTest {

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

    /** Fake STT engine recording the expected/upcoming words it was given, as well as emitted tokens. */
    private class RecordingSttEngine : SpeechRecognitionEngine {
        val tokens = MutableSharedFlow<List<RecognizedSpeechToken>>(extraBufferCapacity = 8)
        override val recognizedTokens: SharedFlow<List<RecognizedSpeechToken>> = tokens
        override val state: StateFlow<SttEngineState> = MutableStateFlow(SttEngineState.IDLE)
        override val lastLatencyMillis: StateFlow<Long> = MutableStateFlow(0L)
        override val activeProvider: SttProviderRank = SttProviderRank.SIMULATED_DETERMINISTIC

        var startedExpectedWords: List<String>? = null
        val positions = mutableListOf<List<String>>()

        override suspend fun requestMicrophonePermission(): Boolean = true

        override suspend fun startListening(languageIso: String, expectedWords: List<String>) {
            startedExpectedWords = expectedWords
        }

        override suspend fun stopListening() {}

        override fun updateExpectedPosition(nextWords: List<String>) {
            positions.add(nextWords)
        }

        override suspend fun emitSimulatedWords(words: List<String>, confidence: Float) {
            tokens.emit(
                words.map {
                    RecognizedSpeechToken(rawWord = it, normalizedWord = it, confidence = confidence, timestampMillis = 0L)
                }
            )
        }
    }

    private fun setReading(
        repo: se.lixo.app.data.repository.LixoRepository,
        level: se.lixo.app.domain.model.CampaignLevel,
        task: se.lixo.app.domain.model.HomeworkTask,
        stt: RecordingSttEngine,
        onScore: (ReadingScoreResult) -> Unit
    ) {
        compose.setContent {
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    ReadingActivityScreen(
                        level = level,
                        task = task,
                        alignmentEngine = remember { ForcedAlignmentEngine() },
                        sttEngine = stt,
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = true,
                        lookupDictionary = { repo.lookupDictionaryWord(it) },
                        onFinishReadingSession = { score, _ ->
                            onScore(score)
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

    @Test
    fun swallowedShortWords_noPracticeList() {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == "level_1" }
        val task = repo.tasksById.value.getValue(level.taskId)
        val stt = RecordingSttEngine()
        var score: ReadingScoreResult? = null

        setReading(repo, level, task, stt) { score = it }
        startAiSession()
        compose.waitUntil(5_000) { stt.tokens.subscriptionCount.value > 0 }

        val tokens = ForcedAlignmentEngine().tokenizeStory(task.textContent!!)
            .filter { it.normalizedText.length > 2 }
            .map { RecognizedSpeechToken(it.displayText, it.normalizedText, 0.95f, 0L) }

        compose.runOnIdle {
            assertTrue(stt.tokens.tryEmit(tokens))
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.waitUntil(5_000) { score != null }

        assertTrue(score!!.struggledWordsToLog.isEmpty())
        compose.onNodeWithText(LixoStrings.READING_PRACTICE_WORDS_TITLE).assertDoesNotExist()

        assertTrue(stt.startedExpectedWords?.contains("leckso") == true)
        assertTrue(stt.startedExpectedWords?.contains("lixo") == true)
        assertTrue(stt.positions.isNotEmpty())
        assertTrue(stt.positions.first().firstOrNull() == "lixo")

        shot("036_no_false_practice_words")
    }

    @Test
    fun inventedNameAlias_lixoNotYellow() {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.id == "level_1" }
        val task = repo.tasksById.value.getValue(level.taskId)
        val stt = RecordingSttEngine()
        var score: ReadingScoreResult? = null

        setReading(repo, level, task, stt) { score = it }
        startAiSession()
        compose.waitUntil(5_000) { stt.tokens.subscriptionCount.value > 0 }

        val tokens = ForcedAlignmentEngine().tokenizeStory(task.textContent!!).map {
            if (it.normalizedText == "lixo") {
                RecognizedSpeechToken("leckso", "leckso", 0.95f, 0L)
            } else {
                RecognizedSpeechToken(it.displayText, it.normalizedText, 0.95f, 0L)
            }
        }

        compose.runOnIdle {
            assertTrue(stt.tokens.tryEmit(tokens))
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.waitUntil(5_000) { score != null }

        assertTrue(score!!.struggledWordsToLog.isEmpty())
        compose.onNodeWithText(LixoStrings.READING_PRACTICE_WORDS_TITLE).assertDoesNotExist()

        shot("036_alias_lixo")
    }

    @Test
    fun tutorial_aliasAndSwallowedWords_noYellow() {
        val profile = ChildProfile(id = "p_tutorial_036", displayName = "Ella", tutorialCompleted = false)
        val stt = RecordingSttEngine()

        compose.setContent {
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    ReadingIntroductionScreen(
                        profile = profile,
                        alignmentEngine = remember { ForcedAlignmentEngine() },
                        sttEngine = stt,
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = false,
                        onTutorialCompleted = {},
                        onCloseToMap = {}
                    )
                }
            }
        }

        compose.onNodeWithText(LixoStrings.TUTORIAL_ALLOW_MIC_BTN.uppercase()).performClick()
        compose.waitForIdle()
        compose.waitUntil(5_000) { stt.tokens.subscriptionCount.value > 0 }

        val tokens = ForcedAlignmentEngine().tokenizeStory(BalanceConfig.TUTORIAL_STORY_SV)
            .filter { it.index != 3 && it.index != 6 }
            .map { token ->
                if (token.normalizedText == "lixo") {
                    RecognizedSpeechToken("leckso", "leckso", 0.95f, 0L)
                } else {
                    RecognizedSpeechToken(token.displayText, token.normalizedText, 0.95f, 0L)
                }
            }

        compose.runOnIdle {
            assertTrue(stt.tokens.tryEmit(tokens))
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()

        compose.onNodeWithText(LixoStrings.TUTORIAL_CONTINUE_TO_READING_BTN.uppercase()).assertExists()
        compose.onNodeWithText(LixoStrings.READING_CONTINUE_WITH_YELLOW_BTN.uppercase()).assertDoesNotExist()

        shot("036_tutorial_no_yellow")
    }

    @Test
    fun slowReadingPartialPrefixes_bana7CompletesWithZeroYellowWords() {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.title.contains("Taket av Löv") }
        val task = repo.tasksById.value.getValue(level.taskId)
        val stt = RecordingSttEngine()
        var score: ReadingScoreResult? = null

        setReading(repo, level, task, stt) { score = it }
        startAiSession()
        compose.waitUntil(5_000) { stt.tokens.subscriptionCount.value > 0 }

        // Original-case proper nouns must be included alongside lowercase & aliases for biasing.
        assertTrue(stt.startedExpectedWords?.contains("Lixo") == true)
        assertTrue(stt.startedExpectedWords?.contains("Billy") == true)

        val tracker = SttUtteranceTracker()
        val frames = listOf(
            "lik" to false,
            "likso och billy går längre in på st" to false,
            "likso och billy går längre in på stigen högst upp bildar gr" to false,
            "likso och billy går längre in på stigen högst upp bildar grenarna ett ta" to false,
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv" to true,
            "nästan allt sol ljus" to false,
            "nästan allt solljus stannar där uppe i toppen nere på mar är" to false,
            "nästan allt solljus stannar där uppe i toppen nere på marken är det sv" to false,
            "nästan allt solljus stannar där uppe i toppen nere på marken är det svalt och skuggit" to true,
            "plötslit slutar den sma" to false,
            "plötslit slutar den smala stigen" to true
        )

        frames.forEachIndexed { idx, (transcript, isFinal) ->
            if (idx == 5 || idx == 9) tracker.reset()
            val fresh = tracker.consumeBundle(listOf(transcript), null, isFinal = isFinal, timestampMillis = idx * 200L)
            if (fresh.isNotEmpty()) {
                compose.runOnIdle {
                    assertTrue(stt.tokens.tryEmit(fresh))
                }
                compose.mainClock.advanceTimeBy(150)
                compose.waitForIdle()
            }
        }

        compose.waitUntil(5_000) { score != null }
        assertTrue(score!!.struggledWordsToLog.isEmpty())
        compose.onNodeWithText(LixoStrings.READING_PRACTICE_WORDS_TITLE).assertDoesNotExist()

        shot("stt_bana7_slow_reading_clean")
    }

    @Test
    fun mergedAdjacentWords_mjolbladenCompletesCleanly() {
        val repo = DummyData.populatedRepository()
        val level = repo.levels.value.first { it.title.contains("Jordens Gröna Lungor") }
        val task = repo.tasksById.value.getValue(level.taskId)
        val stt = RecordingSttEngine()
        var score: ReadingScoreResult? = null

        setReading(repo, level, task, stt) { score = it }
        startAiSession()
        compose.waitUntil(5_000) { stt.tokens.subscriptionCount.value > 0 }

        val tracker = SttUtteranceTracker()
        val frames = listOf(
            "träden i djungeln är jättehöga deras gröna blad fångar solens ljus" to true,
            "av ljus och vatten gör" to false,
            "av ljus och vatten mjölbladen" to false,
            "av ljus och vatten mjölbladen nytt syre" to true,
            "alla djur på jorden behöver syre för att andas" to true,
            "billy drar ett djupt andetag vilken frisk luft säger lixo" to true
        )

        frames.forEachIndexed { idx, (transcript, isFinal) ->
            if (idx in listOf(1, 4, 5)) tracker.reset()
            val fresh = tracker.consumeBundle(listOf(transcript), null, isFinal = isFinal, timestampMillis = idx * 200L)
            if (fresh.isNotEmpty()) {
                compose.runOnIdle {
                    assertTrue(stt.tokens.tryEmit(fresh))
                }
                compose.mainClock.advanceTimeBy(150)
                compose.waitForIdle()
            }
        }

        compose.waitUntil(5_000) { score != null }
        assertTrue(score!!.struggledWordsToLog.isEmpty())
        compose.onNodeWithText(LixoStrings.READING_PRACTICE_WORDS_TITLE).assertDoesNotExist()

        shot("094_merged_words_mjolbladen_clean")
    }
}
