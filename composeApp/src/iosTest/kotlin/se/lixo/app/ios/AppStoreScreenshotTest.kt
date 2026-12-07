package se.lixo.app.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.posix.getenv
import se.lixo.app.data.remote.fake.FakeFriendCloud
import se.lixo.app.data.remote.fake.FakeFriendCloudStore
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.ItemPool
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.ReadingMode
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.inferPracticeSubject
import se.lixo.app.domain.social.randomNickname
import se.lixo.app.platform.RecognizedSpeechToken
import se.lixo.app.platform.SpeechRecognitionEngine
import se.lixo.app.platform.SttEngineState
import se.lixo.app.platform.SttProviderRank
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.components.geo.MAP_COUNTRY_TAG_PREFIX
import se.lixo.app.ui.screens.math.MATH_CHOICE_TAG_PREFIX
import se.lixo.app.ui.screens.math.MATH_MAP_LOADING_TAG
import se.lixo.app.ui.screens.math.MATH_PROMPT_TAG
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.screens.reading.ReadingActivityScreen
import se.lixo.app.ui.screens.wardrobe.WARDROBE_ITEM_GRID_TAG
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme
import kotlin.random.Random
import kotlin.test.Test
import kotlin.time.Clock

/**
 * iOS mirror of Android's `PlayStoreScreenshotTest`: captures the same curated set of marketing
 * screenshots for Apple App Store Connect:
 * - `iphone/`: 1206x2622 PNG (402x874 pt @ 3x — iPhone 6.3" Dynamic Island medium display)
 * - `ipad/`:   2064x2752 PNG (1032x1376 pt @ 2x — iPad 13" display)
 *
 * Output root is read from `LIXO_APP_STORE_SCREENSHOT_DIR` (forwarded via
 * `SIMCTL_CHILD_LIXO_APP_STORE_SCREENSHOT_DIR` by `tools/screenshots/capture_app_store.sh`),
 * falling back to `<NSTemporaryDirectory>/lixo_app_store_screenshots` during normal test runs.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalForeignApi::class)
class AppStoreScreenshotTest {

    private data class DeviceSpec(
        val subdir: String,
        val size: Size,
        val density: Density,
    )

    private companion object {
        /** 2026-06-15T12:00:00Z: a date outside any holiday event, so no "God Jul!" banner. */
        const val APP_STORE_NOW_MILLIS = 1_781_524_800_000L

        /** iPhone 6.3" Dynamic Island (medium display): 1206 x 2622 px (402 x 874 pt @ 3x). */
        val IPHONE = DeviceSpec("iphone", Size(1206f, 2622f), Density(3f))

        /** iPad 13" display (portrait): 2064 x 2752 px (1032 x 1376 pt @ 2x). */
        val IPAD = DeviceSpec("ipad", Size(2064f, 2752f), Density(2f))
    }

    /** Recognizer stub: never hears anything on its own; the test emits tokens by hand. */
    private class SilentSttEngine : SpeechRecognitionEngine {
        val tokens = MutableSharedFlow<List<RecognizedSpeechToken>>(extraBufferCapacity = 16)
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

    private fun outputDir(subdir: String): String {
        val base = getenv("LIXO_APP_STORE_SCREENSHOT_DIR")?.toKString()?.takeIf { it.isNotBlank() }
            ?: "${NSTemporaryDirectory().trimEnd('/')}/lixo_app_store_screenshots"
        return "${base.trimEnd('/')}/$subdir"
    }

    private fun ComposeUiTest.shot(spec: DeviceSpec, name: String) {
        waitForIdle()
        val imageBitmap = onRoot().captureToImage()
        val skiaBitmap = imageBitmap.asSkiaBitmap()
        val pngData = Image.makeFromBitmap(skiaBitmap).encodeToData(EncodedImageFormat.PNG)
            ?: error("Failed to encode PNG for ${spec.subdir}/$name")
        val pngBytes = pngData.bytes
        val dirPath = outputDir(spec.subdir)
        NSFileManager.defaultManager.createDirectoryAtPath(
            dirPath,
            withIntermediateDirectories = true,
            attributes = null,
            error = null
        )
        val fullPath = "$dirPath/$name.png"
        val nsData = pngBytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = pngBytes.size.toULong())
        }
        check(nsData.writeToFile(fullPath, atomically = true)) {
            "Failed to write screenshot PNG to $fullPath"
        }
    }

    private fun ComposeUiTest.click(text: String) {
        val candidates = onAllNodesWithText(text, substring = false, ignoreCase = true)
        val node = if (candidates.fetchSemanticsNodes().isNotEmpty()) {
            candidates.onFirst()
        } else {
            onAllNodesWithText(text, substring = true, ignoreCase = true).onFirst()
        }
        try {
            node.performScrollTo()
        } catch (_: Throwable) {
            // Node is already visible or not inside a scrollable container (e.g. bottom bar)
        }
        node.performClick()
        waitForIdle()
    }

    // --- iPhone (1206x2622) ---

    @Test fun iphone_mapWardrobeAndFriends() = captureMapWardrobeAndFriends(IPHONE)
    @Test fun iphone_readingStory() = captureReadingStory(IPHONE)
    @Test fun iphone_mathQuestion() = renderQuestion(IPHONE, "level_24", "03_math_question")
    @Test fun iphone_mathClockQuestion() = captureMathClockQuestion(IPHONE)
    @Test fun iphone_englishQuestion() = renderQuestion(IPHONE, "level_5", "04_english_question")
    @Test fun iphone_flagsQuestion() = captureFlagsQuestion(IPHONE)
    @Test fun iphone_worldMapQuestion() = captureWorldMapQuestion(IPHONE)

    // --- iPad 13" (2064x2752) ---

    @Test fun ipad_mapWardrobeAndFriends() = captureMapWardrobeAndFriends(IPAD)
    @Test fun ipad_readingStory() = captureReadingStory(IPAD)
    @Test fun ipad_mathQuestion() = renderQuestion(IPAD, "level_24", "03_math_question")
    @Test fun ipad_mathClockQuestion() = captureMathClockQuestion(IPAD)
    @Test fun ipad_englishQuestion() = renderQuestion(IPAD, "level_5", "04_english_question")
    @Test fun ipad_flagsQuestion() = captureFlagsQuestion(IPAD)
    @Test fun ipad_worldMapQuestion() = captureWorldMapQuestion(IPAD)

    // --- Shared capture flows ---

    private fun captureMapWardrobeAndFriends(spec: DeviceSpec) = runSkikoComposeUiTest(
        size = spec.size,
        density = spec.density
    ) {
        setContent {
            LixoApp(
                repository = populatedStoreRepository(),
                showDebugUi = false,
                nowMillis = { APP_STORE_NOW_MILLIS },
            )
        }

        click(LixoStrings.MAP_PLAY_LEVEL_BTN) // tutorial already completed -> map
        onNodeWithText(LixoStrings.NAV_AVATAR).assertExists()
        shot(spec, "01_campaign_map")

        click(LixoStrings.NAV_AVATAR)
        waitUntil(timeoutMillis = 10_000) {
            onAllNodesWithTag("friend_plot_friend_device_1", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag("friend_plot_friend_device_1", useUnmergedTree = true).assertExists()
        onNodeWithTag("friend_plot_friend_device_2", useUnmergedTree = true).assertExists()
        shot(spec, "08_friends")

        click(LixoStrings.AVATAR_MAP_DRESS_UP_BTN)
        onNodeWithTag(WARDROBE_ITEM_GRID_TAG).assertExists()
        shot(spec, "07_wardrobe")
    }

    private fun captureReadingStory(spec: DeviceSpec) = runSkikoComposeUiTest(
        size = spec.size,
        density = spec.density
    ) {
        val repo = populatedStoreRepository()
        val level = repo.levels.value.first { it.id == "level_1" }
        val task = repo.tasksById.value.getValue(level.taskId)
        val words = ForcedAlignmentEngine()
            .startSession(task.textContent ?: "", ReadingMode.AI_LISTENING, false)
            .words
        val stt = SilentSttEngine()

        setContent {
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    ReadingActivityScreen(
                        level = level,
                        task = task,
                        alignmentEngine = remember { ForcedAlignmentEngine() },
                        sttEngine = stt,
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = false,
                        lookupDictionary = { repo.lookupDictionaryWord(it) },
                        onFinishReadingSession = { _, _ -> error("Not used in screenshot runs") },
                        content = repo.content.active.value,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {}
                    )
                }
            }
        }

        onNodeWithText("STARTA LÄSNING").performScrollTo()
        mainClock.autoAdvance = false
        try {
            onNodeWithText("STARTA LÄSNING").performClick()
            mainClock.advanceTimeBy(50)
            // Child has read the first dozen words: they turn green, the next one is highlighted.
            runOnIdle {
                stt.tokens.tryEmit(
                    words.take(12).map { RecognizedSpeechToken(it.displayText, it.normalizedText, 0.96f, 0L) }
                )
            }
            mainClock.advanceTimeBy(800)
            waitForIdle()
            onNodeWithTag("reading_word_0").assertExists()
            onNodeWithText(LixoStrings.READING_MODE_SELECT_TITLE).assertDoesNotExist()
            shot(spec, "02_reading_story")
        } finally {
            mainClock.autoAdvance = true
        }
    }

    private fun captureMathClockQuestion(spec: DeviceSpec) = runSkikoComposeUiTest(
        size = spec.size,
        density = spec.density
    ) {
        val repo = populatedStoreRepository()
        val level = repo.levels.value.first { it.id == "level_76" }
        val base = repo.tasksById.value.getValue(level.taskId)
        val clockFirst = base.mathProblems.filter { it.visualClockHour != null } +
            base.mathProblems.filter { it.visualClockHour == null }
        require(clockFirst.any { it.visualClockHour != null }) {
            "level_76 should include clock problems"
        }
        setQuestionContent(repo, level, base.copy(mathProblems = clockFirst))

        onNodeWithTag(MATH_PROMPT_TAG).assertExists()
        onNodeWithTag(MATH_CHOICE_TAG_PREFIX + "0").assertExists()
        onNodeWithText("Vad är klockan?", substring = true).assertExists()
        shot(spec, "09_math_clock")
    }

    private fun captureFlagsQuestion(spec: DeviceSpec) = runSkikoComposeUiTest(
        size = spec.size,
        density = spec.density
    ) {
        val repo = populatedStoreRepository()
        val level = repo.levels.value.first { it.id == "level_161" }
        val task = repo.tasksById.value.getValue(level.taskId)
        setQuestionContent(repo, level, task)

        onNodeWithTag(MATH_PROMPT_TAG).assertExists()
        onNodeWithText("Vilken flagga har", substring = true).assertExists()
        onAllNodesWithContentDescription(LixoStrings.FLAG_CHOICE_A11Y).assertCountEquals(4)
        shot(spec, "05_flags")
    }

    private fun captureWorldMapQuestion(spec: DeviceSpec) = runSkikoComposeUiTest(
        size = spec.size,
        density = spec.density
    ) {
        val repo = populatedStoreRepository()
        val level = repo.levels.value.first { it.id == "level_191" }
        val baseTask = repo.tasksById.value.getValue(level.taskId)
        // Ask about Sverige first so the Nordic crop with a familiar country is on screen.
        val task = baseTask.copy(
            mapQuestions = baseTask.mapQuestions.sortedBy { if (it.countryIso2 == "se") 0 else 1 }
        )
        setQuestionContent(repo, level, task)

        waitUntil(timeoutMillis = 30_000) {
            onAllNodesWithTag(MAP_COUNTRY_TAG_PREFIX + "se").fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(MATH_MAP_LOADING_TAG).assertDoesNotExist()
        onNodeWithText("Klicka på Sverige på kartan!").assertExists()
        shot(spec, "06_world_map")
    }

    private fun renderQuestion(
        spec: DeviceSpec,
        levelId: String,
        shotName: String,
        extraAssert: (ComposeUiTest.() -> Unit)? = null
    ) = runSkikoComposeUiTest(
        size = spec.size,
        density = spec.density
    ) {
        val repo = populatedStoreRepository()
        val level = repo.levels.value.first { it.id == levelId }
        val task = repo.tasksById.value.getValue(level.taskId)
        setQuestionContent(repo, level, task)

        onNodeWithTag(MATH_PROMPT_TAG).assertExists()
        onNodeWithTag(MATH_CHOICE_TAG_PREFIX + "0").assertExists()
        extraAssert?.invoke(this)
        shot(spec, shotName)
    }

    private fun ComposeUiTest.setQuestionContent(
        repo: LixoRepository,
        level: CampaignLevel,
        task: HomeworkTask,
        choiceSeed: Long = 37L
    ) {
        setContent {
            val content = repo.content.active.value
            LixoTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    MathActivityScreen(
                        level = level,
                        task = task,
                        mathEngine = remember { MathEngine() },
                        ttsEngine = remember { createPlatformTextToSpeechEngine() },
                        showSwedishTtsButtons = false,
                        onLogMathError = { _, _, _, _ -> },
                        onFinishMathSession = { _, _ -> error("Not used in screenshot runs") },
                        content = content,
                        onEquipItem = {},
                        onSelectAvatar = {},
                        onCloseToMap = {},
                        choiceSeed = choiceSeed
                    )
                }
            }
        }
        waitForIdle()
    }

    /**
     * Mirror of Android's `DummyData.populatedRepository`: "Saga" mock profile with curated
     * wardrobe (no bladed weapons), campaign + geography progress, parent dashboard data, and
     * two extra friends for Kompisbyn.
     */
    private fun populatedStoreRepository(geographyLevelsDone: Int = 8): LixoRepository {
        val friendCloudStore = FakeFriendCloudStore()
        val repo = LixoRepository(
            IosFakeCloudGateway(),
            friendCloud = FakeFriendCloud("dummy_user", friendCloudStore),
            isDebugBuild = true,
            profileStore = null,
            content = IosTestContent.repository
        )
        val now = Clock.System.now().toEpochMilliseconds()
        val profileId = repo.profiles.value.first().id

        val content = repo.content.active.value
        val allItems = content.items
            .filter { it.pool == ItemPool.STANDARD && it.eventId == null && !it.retired }
            .filterNot { isBladedWeaponForStoreListing(it.id, content.itemName(it)) }
        val curated = EquipmentSlot.entries.flatMap { slot ->
            val bySlot = allItems.filter { it.slot == slot }
            fun ofRarity(rarity: Rarity) = bySlot.filter { it.rarity == rarity }
            val flashy = ofRarity(Rarity.LEGENDARY).take(2) + ofRarity(Rarity.EPIC).take(2)
            when {
                flashy.isNotEmpty() -> flashy
                ofRarity(Rarity.RARE).isNotEmpty() -> ofRarity(Rarity.RARE).take(2)
                ofRarity(Rarity.UNCOMMON).isNotEmpty() -> ofRarity(Rarity.UNCOMMON).take(2)
                else -> ofRarity(Rarity.COMMON).take(2)
            }
        }
        curated.forEach { repo.unlockWardrobeItem(it.id) }
        curated.distinctBy { it.slot }.forEach { item ->
            when (item.slot) {
                EquipmentSlot.HAND_RIGHT -> {
                    val safeRight = listOf(
                        "item_hand_right_lila_milkshake",
                        "item_hand_right_ljusa_ogon_mikrofon",
                        "item_hand_right_trollstav_rostbrun",
                        "item_hand_right_trollstav_solgyllene",
                        "item_hand_right_trollstav_kungabla",
                    ).firstOrNull { id -> content.itemsById[id] != null }
                    if (safeRight != null) repo.unlockWardrobeItem(safeRight)
                    repo.equipItemOnActiveProfile(EquipmentSlot.HAND_RIGHT, safeRight)
                }
                EquipmentSlot.HAND_LEFT -> {
                    repo.equipItemOnActiveProfile(EquipmentSlot.HAND_LEFT, null)
                }
                EquipmentSlot.SHOULDERS_BACK -> {
                    repo.equipItemOnActiveProfile(EquipmentSlot.SHOULDERS_BACK, null)
                }
                EquipmentSlot.TAIL -> {
                    val safeTail = listOf(
                        "item_tail_kattsvans_vintervit",
                        "item_tail_kattsvans_lavendellila",
                        "item_tail_hundsvans_regnbags",
                    ).firstOrNull { id -> content.itemsById[id] != null }
                    if (safeTail != null) repo.unlockWardrobeItem(safeTail)
                    repo.equipItemOnActiveProfile(EquipmentSlot.TAIL, safeTail)
                }
                else -> repo.equipItemOnActiveProfile(item.slot, item.id)
            }
        }

        var totalStars = 0
        for (order in 1..12) {
            val stars = 1 + (order % 3)
            totalStars += stars
            repo.saveLevelProgress(
                LevelProgress(
                    profileId = profileId,
                    levelId = "level_$order",
                    levelOrder = order,
                    starsEarned = stars,
                    completedInAiMode = order % 2 == 1,
                    bestTimeSeconds = 70 + order * 4,
                    bestWpm = if (order % 2 == 1) 55 + order else 0,
                    completedTimedChallenge = order % 4 == 1,
                    timesCompleted = 1 + order % 3,
                    updatedAtEpochMillis = now
                )
            )
        }

        BalanceConfig.PARALLEL_TRACK_COURSE_IDS.forEach { courseId ->
            repo.levels.value
                .filter { it.courseId == courseId }
                .sortedBy { it.order }
                .take(geographyLevelsDone)
                .forEach { level ->
                    val stars = 2 + (level.order % 2)
                    totalStars += stars
                    repo.saveLevelProgress(
                        LevelProgress(
                            profileId = profileId,
                            levelId = level.id,
                            levelOrder = level.order,
                            starsEarned = stars,
                            completedInAiMode = false,
                            bestTimeSeconds = 40 + level.order,
                            bestWpm = 0,
                            completedTimedChallenge = level.order % 3 == 0,
                            timesCompleted = 1,
                            updatedAtEpochMillis = now
                        )
                    )
                }
        }

        val current = repo.profiles.value.first { it.id == profileId }
        repo.updateProfile(
            current.copy(
                tutorialCompleted = true,
                totalStars = totalStars,
                currentLevelOrder = 13,
                currentStreakDays = 5,
                bestStreakDays = 9,
                updatedAtEpochMillis = now
            )
        )

        repo.saveDailyActivity(
            DailyActivityRecord(
                profileId = profileId,
                calendarDateIso = repo.currentLocalDateIso(),
                readingSecondsCompleted = 11 * 60,
                readingTasksCompleted = 2,
                mathProblemsCompleted = 14,
                mathTasksCompleted = 2,
                englishTasksCompleted = 1,
                wordsReadCount = 180
            )
        )
        listOf("riddarvagn", "porlar", "glittrande", "skogsbrynet", "mässingskompass").forEachIndexed { i, word ->
            repeat(i + 1) { repo.logStruggledWord(profileId, word, "level_${i + 1}") }
        }
        repo.logMathError(profileId, MathProblemType.entries.first(), "7 + 8 = ?", 2, 1, subject = Subject.MATH)
        MathProblemType.entries.drop(1).take(2).forEachIndexed { i, type ->
            val prompt = "Dummy-uppgift ${i + 1}"
            repo.logMathError(profileId, type, prompt, 1 + i, 2, subject = inferPracticeSubject(type, prompt))
        }

        runBlocking {
            listOf("friend_device_1" to "avatar_dog", "friend_device_2" to "avatar_princess").forEach { (uid, avatarId) ->
                val friendDevice = FakeFriendCloud(uid, friendCloudStore)
                val cardId = friendDevice.upsertMyCard(
                    cardId = null,
                    nick = randomNickname(content.nicknameWords, Random(uid.hashCode())),
                    appearance = AvatarAppearance(avatarId = avatarId)
                ).getOrThrow()
                val invite = friendDevice.createInvite(cardId).getOrThrow()
                repo.addFriendByCode(invite.code, fromQr = false)
            }
        }

        return repo
    }

    private fun isBladedWeaponForStoreListing(itemId: String, itemName: String): Boolean {
        val blob = "$itemId $itemName".lowercase()
            .replace('ä', 'a').replace('ö', 'o').replace('å', 'a')
        return listOf(
            "svard", "sword", "kniv", "knife", "dolk", "dagger",
            "yxa", "axe", "klinga", "sabel", "katana",
        ).any { it in blob }
    }
}
