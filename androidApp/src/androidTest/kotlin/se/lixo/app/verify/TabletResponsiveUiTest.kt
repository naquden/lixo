package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.AchievementEngine
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.Subject
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.NoOpTextToSpeechEngine
import se.lixo.app.screenshots.DummyData
import se.lixo.app.screenshots.FakeCloudGateway
import se.lixo.app.ui.components.avatar.avatarContentDescription
import se.lixo.app.ui.components.challenge.CHALLENGE_CARD_TAG_PREFIX
import se.lixo.app.ui.components.geo.MAP_PICKER_TAG
import se.lixo.app.ui.screens.map.CampaignMapScreen
import se.lixo.app.ui.screens.math.MATH_CHOICE_TAG_PREFIX
import se.lixo.app.ui.screens.math.MATH_MAP_LOADING_TAG
import se.lixo.app.ui.screens.math.MathActivityScreen
import se.lixo.app.ui.screens.social.TrophiesScreen
import se.lixo.app.ui.screens.wardrobe.WARDROBE_AVATAR_STAGE_TAG
import se.lixo.app.ui.screens.wardrobe.WARDROBE_ITEM_GRID_TAG
import se.lixo.app.ui.screens.wardrobe.WardrobeScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies plan 093 (tablet portrait & landscape responsive UI) against the real composables at
 * forced tablet dimensions (`DpSize(1032.dp, 1376.dp)` portrait and `DpSize(1280.dp, 800.dp)`
 * landscape) on `emulator-5554`.
 */
class TabletResponsiveUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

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
        outDir = File(baseDir, "lixo_screenshots/verify093").apply { mkdirs() }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun newRepo(): LixoRepository = LixoRepository(
        FakeCloudGateway(),
        lexiconCache = null,
        isDebugBuild = true,
        profileStore = null,
        content = TestContent.repository
    )

    @Test
    fun wardrobe_tabletPortrait_fillsWidthWithMultiColumnGrid_andShowsAllSlots() {
        val repo = newRepo()
        val content = repo.content.active.value
        val hats = content.items.filter { it.slot == EquipmentSlot.HAT }.take(5)
        hats.forEach { repo.unlockWardrobeItem(it.id) }

        compose.setContent {
            val profile = repo.profiles.collectAsState().value.first()
            val unlocked = repo.unlockedItemIds.collectAsState().value
            val activeContent = repo.content.active.collectAsState().value
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(1032.dp, 1376.dp))
            ) {
                LixoTheme {
                    WardrobeScreen(
                        profile = profile,
                        content = activeContent,
                        unlockedItemIds = unlocked,
                        ttsEngine = NoOpTextToSpeechEngine,
                        showSwedishTtsButtons = false,
                        onSelectAvatar = repo::selectAvatarOnActiveProfile,
                        onEquipSlotItem = repo::equipItemOnActiveProfile,
                        onCustomizeBaseTraits = { tint, e, s -> repo.customizeBaseAppearanceOnActiveProfile(tint, e, s) },
                        onBack = {}
                    )
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag(WARDROBE_AVATAR_STAGE_TAG).assertIsDisplayed()
        compose.onNodeWithTag(WARDROBE_ITEM_GRID_TAG).assertIsDisplayed()

        // All 10 equipment slot pills are visible simultaneously without scrolling.
        EquipmentSlot.entries.forEach { slot ->
            compose.onNodeWithText(LixoStrings.slotName(slot)).assertIsDisplayed()
        }

        val gridBounds = compose.onNodeWithTag(WARDROBE_ITEM_GRID_TAG).getUnclippedBoundsInRoot()
        val cardLefts = mutableListOf<Float>()
        var minLeft = Float.MAX_VALUE
        var maxRight = Float.MIN_VALUE

        val labels = listOf(LixoStrings.WARDROBE_NONE_ITEM) + hats.map { content.itemName(it) }
        labels.forEach { label ->
            val bounds = compose.onNodeWithText(label).getUnclippedBoundsInRoot()
            cardLefts += bounds.left.value
            if (bounds.left.value < minLeft) minLeft = bounds.left.value
            if (bounds.right.value > maxRight) maxRight = bounds.right.value
        }

        // Group distinct x-columns (within 24dp bucket).
        val distinctColumns = cardLefts.sorted().fold(mutableListOf<Float>()) { acc, x ->
            if (acc.isEmpty() || abs(x - acc.last()) > 24f) acc.add(x)
            acc
        }
        assertTrue(
            "Expected >= 4 distinct columns on tablet portrait, got ${distinctColumns.size} ($distinctColumns)",
            distinctColumns.size >= 4
        )
        val gridWidth = (gridBounds.right - gridBounds.left).value
        val usedSpan = maxRight - minLeft
        assertTrue(
            "Expected cards to span > 60% of grid width ($usedSpan / $gridWidth)",
            usedSpan > gridWidth * 0.60f
        )

        shot("093_wardrobe_ipad_portrait")
    }

    @Test
    fun wardrobe_tabletLandscape_rendersTwoPaneSideBySide() {
        val repo = newRepo()
        val content = repo.content.active.value
        val hats = content.items.filter { it.slot == EquipmentSlot.HAT }.take(12)
        hats.forEach { repo.unlockWardrobeItem(it.id) }

        compose.setContent {
            val profile = repo.profiles.collectAsState().value.first()
            val unlocked = repo.unlockedItemIds.collectAsState().value
            val activeContent = repo.content.active.collectAsState().value
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 800.dp))
            ) {
                LixoTheme {
                    WardrobeScreen(
                        profile = profile,
                        content = activeContent,
                        unlockedItemIds = unlocked,
                        ttsEngine = NoOpTextToSpeechEngine,
                        showSwedishTtsButtons = false,
                        onSelectAvatar = repo::selectAvatarOnActiveProfile,
                        onEquipSlotItem = repo::equipItemOnActiveProfile,
                        onCustomizeBaseTraits = { tint, e, s -> repo.customizeBaseAppearanceOnActiveProfile(tint, e, s) },
                        onBack = {}
                    )
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag(WARDROBE_AVATAR_STAGE_TAG).assertIsDisplayed()
        compose.onNodeWithTag(WARDROBE_ITEM_GRID_TAG).assertIsDisplayed()

        val stageBounds = compose.onNodeWithTag(WARDROBE_AVATAR_STAGE_TAG).getUnclippedBoundsInRoot()
        val gridBounds = compose.onNodeWithTag(WARDROBE_ITEM_GRID_TAG).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected avatar stage (${stageBounds.right}) to sit left of item grid (${gridBounds.left})",
            stageBounds.right <= gridBounds.left + 8.dp
        )

        // Equip a hat and verify the avatar content description updates.
        val targetHat = hats.first()
        compose.onNodeWithText(content.itemName(targetHat)).performClick()
        compose.waitForIdle()
        val expectedDesc = avatarContentDescription(content, repo.profiles.value.first().appearance)
        compose.onNodeWithContentDescription(expectedDesc).assertIsDisplayed()

        shot("093_wardrobe_tablet_landscape")
    }

    @Test
    fun mathAndFlagsAndMap_tabletLandscape_fitViewportWithoutOverflow() {
        val repo = DummyData.populatedRepository()
        val content = repo.content.active.value
        val levels = repo.levels.value
        val tasksById = repo.tasksById.value

        val mathLevel = levels.first { it.subject == Subject.MATH }
        val mathTask = tasksById.getValue(mathLevel.taskId)
        val flagLevel = levels.first { it.id == "level_161" }
        val flagTask = tasksById.getValue(flagLevel.taskId)
        val mapLevel = levels.first { it.id == "level_191" }
        val mapTask = tasksById.getValue(mapLevel.taskId)

        val phase = mutableStateOf(0) // 0 = math, 1 = flags, 2 = map

        compose.setContent {
            val currentPhase = phase.value
            val (level, task) = when (currentPhase) {
                0 -> mathLevel to mathTask
                1 -> flagLevel to flagTask
                else -> mapLevel to mapTask
            }
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 800.dp))
            ) {
                LixoTheme {
                    Box(Modifier.fillMaxSize().testTag("tablet_viewport_root")) {
                        androidx.compose.runtime.key(currentPhase) {
                            MathActivityScreen(
                                level = level,
                                task = task,
                                mathEngine = remember { MathEngine() },
                                ttsEngine = NoOpTextToSpeechEngine,
                                showSwedishTtsButtons = false,
                                onLogMathError = { _, _, _, _ -> },
                                onFinishMathSession = { _, _ -> error("Not used") },
                                content = content,
                                onEquipItem = {},
                                onSelectAvatar = {},
                                onCloseToMap = {},
                                choiceSeed = 42L
                            )
                        }
                    }
                }
            }
        }

        // 1. Math question: 2x2 choice grid, all 4 displayed within root bounds.
        compose.waitForIdle()
        val rootBounds = compose.onNodeWithTag("tablet_viewport_root").getUnclippedBoundsInRoot()
        val b0 = compose.onNodeWithTag("${MATH_CHOICE_TAG_PREFIX}0").assertIsDisplayed().getUnclippedBoundsInRoot()
        val b1 = compose.onNodeWithTag("${MATH_CHOICE_TAG_PREFIX}1").assertIsDisplayed().getUnclippedBoundsInRoot()
        val b2 = compose.onNodeWithTag("${MATH_CHOICE_TAG_PREFIX}2").assertIsDisplayed().getUnclippedBoundsInRoot()
        val b3 = compose.onNodeWithTag("${MATH_CHOICE_TAG_PREFIX}3").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertTrue("Expected choice_0 and choice_1 on same row ($b0 vs $b1)", abs((b0.top - b1.top).value) < 4f)
        assertTrue("Expected choice_1 right of choice_0 ($b0 vs $b1)", b1.left > b0.right)
        assertTrue("Expected choice_2 and choice_3 on second row ($b2 vs $b3)", abs((b2.top - b3.top).value) < 4f && b2.top > b0.bottom)
        assertTrue(
            "Expected all 4 math choices inside root bounds (b3.bottom=${b3.bottom}, root.bottom=${rootBounds.bottom})",
            b3.bottom <= rootBounds.bottom + 2.dp
        )
        shot("093_math_tablet_landscape")

        // 2. Flag question (level_161): all 4 flag cards inside root bounds without scrolling.
        compose.runOnIdle { phase.value = 1 }
        compose.waitForIdle()
        val flagNodes = compose.onAllNodesWithContentDescription(LixoStrings.FLAG_CHOICE_A11Y)
        assertTrue("Expected 4 flag choices", flagNodes.fetchSemanticsNodes().size == 4)
        for (i in 0 until 4) {
            val fb = flagNodes[i].assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(
                "Expected flag choice $i bottom (${fb.bottom}) <= root bottom (${rootBounds.bottom})",
                fb.bottom <= rootBounds.bottom + 2.dp
            )
        }
        shot("093_flags_tablet_landscape")

        // 3. Norden map question (level_191): entire map picker fits inside root bounds without scrolling.
        compose.runOnIdle { phase.value = 2 }
        compose.waitUntil(30_000) {
            compose.onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TestTag, MATH_MAP_LOADING_TAG))
                .fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TestTag, MAP_PICKER_TAG))
                    .fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        val mapBounds = compose.onNodeWithTag(MAP_PICKER_TAG).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Expected map bottom (${mapBounds.bottom}) <= root bottom (${rootBounds.bottom})",
            mapBounds.bottom <= rootBounds.bottom + 2.dp
        )
        shot("093_map_tablet_landscape")
    }

    @Test
    fun campaignMapAndTrophies_tabletPortrait_keepMascotNearNodeAndTwoColumnTrophies() {
        val repo = DummyData.populatedRepository()
        val content = repo.content.active.value
        val profile = repo.profiles.value.first()
        val levels = repo.levels.value
        val courses = repo.courses.value
        val progress = emptyMap<String, se.lixo.app.domain.model.LevelProgress>()
        val achievements = AchievementEngine.withProfileProgress(
            repo.achievements.value,
            profile
        )

        val showTrophies = mutableStateOf(false)

        compose.setContent {
            val trophiesVisible = showTrophies.value
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(1032.dp, 1376.dp))
            ) {
                LixoTheme {
                    if (!trophiesVisible) {
                        CampaignMapScreen(
                            profile = profile,
                            levels = levels,
                            courses = courses,
                            progressByLevelId = progress,
                            progressionEngine = remember { ProgressionAndGiftEngine() },
                            content = content,
                            ttsEngine = NoOpTextToSpeechEngine,
                            showSwedishTtsButtons = false,
                            selectedSubject = Subject.SWEDISH,
                            onSelectSubject = {},
                            onSelectLevel = {},
                            onSelectBonusCourse = {},
                            onSwitchProfileClick = {}
                        )
                    } else {
                        TrophiesScreen(
                            achievements = achievements,
                            ttsEngine = NoOpTextToSpeechEngine
                        )
                    }
                }
            }
        }

        // 1. Campaign map: mascot avatar sits near the START node center (within 280.dp).
        compose.waitForIdle()
        val startBounds = compose.onNodeWithText("START").assertIsDisplayed().getUnclippedBoundsInRoot()
        val mascotDesc = avatarContentDescription(content, profile.appearance)
        val mascotBounds = compose.onNode(hasContentDescription(mascotDesc)).assertIsDisplayed().getUnclippedBoundsInRoot()
        val startCenterX = (startBounds.left + startBounds.right) / 2f
        val mascotCenterX = (mascotBounds.left + mascotBounds.right) / 2f
        val horizDistance = abs((mascotCenterX - startCenterX).value)
        assertTrue(
            "Expected mascot ($mascotCenterX) within 280dp of START ($startCenterX), was ${horizDistance}dp",
            horizDistance <= 280f
        )
        shot("093_campaign_map_tablet_portrait")

        // 2. Trophies: first two ChallengeCards sit side-by-side in 2 columns.
        compose.runOnIdle { showTrophies.value = true }
        compose.waitForIdle()
        val challengeCards = compose.onAllNodes(
            SemanticsMatcher("challenge card") { node ->
                val tag = node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }
                tag != null && tag.startsWith(CHALLENGE_CARD_TAG_PREFIX)
            }
        )
        assertTrue("Expected at least 2 challenge cards", challengeCards.fetchSemanticsNodes().size >= 2)
        val c0 = challengeCards[0].assertIsDisplayed().getUnclippedBoundsInRoot()
        val c1 = challengeCards[1].assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "Expected first two ChallengeCards side-by-side ($c0 vs $c1)",
            abs((c0.top - c1.top).value) < 8f && c1.left > c0.right
        )
        shot("093_trophies_tablet_portrait")
    }
}
