package se.lixo.app.verify

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.ContentRepository
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.CourseBonusCurriculum
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.Course
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.Subject
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createPlatformTextToSpeechEngine
import se.lixo.app.ui.screens.map.CampaignMapScreen
import se.lixo.app.ui.screens.map.MAP_LEVEL_NODE_TAG_PREFIX
import se.lixo.app.ui.theme.LixoTheme

class CourseBonusMapTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        AndroidPlatformContext.init(ctx)
    }

    @Test
    fun bonusNode_unlockedAfterFinalLevel_opensSheetAndStarts() {
        val repo = LixoRepository(
            lexiconCache = null,
            isDebugBuild = true,
            profileStore = null,
            content = ContentRepository.fromJson(TestContent.json, isDebugBuild = true)
        )
        val courses = repo.courses.value
        val levels = repo.levels.value
        val geoCourse = courses.first { it.subject == Subject.GEOGRAPHY }
        val bonusTag = MAP_LEVEL_NODE_TAG_PREFIX + CourseBonusCurriculum.bonusLevelId(geoCourse.id)

        val profile = ChildProfile(id = "p_bonus_ui", displayName = "Saga", totalStars = 90)
        val completedProgress = levels
            .filter { it.subject == Subject.GEOGRAPHY }
            .associate { lvl ->
                lvl.id to LevelProgress(
                    profileId = profile.id,
                    levelId = lvl.id,
                    levelOrder = lvl.order,
                    starsEarned = 3,
                    bestTimeSeconds = 25,
                    bestWpm = 0,
                    completedInAiMode = true
                )
            }

        var launchedCourse: Course? = null

        compose.setContent {
            LixoTheme {
                CampaignMapScreen(
                    profile = profile,
                    levels = levels,
                    progressByLevelId = completedProgress,
                    content = repo.content.active.value,
                    progressionEngine = ProgressionAndGiftEngine(),
                    ttsEngine = createPlatformTextToSpeechEngine(),
                    showSwedishTtsButtons = false,
                    selectedSubject = Subject.GEOGRAPHY,
                    onSelectSubject = {},
                    onSelectLevel = {},
                    onSwitchProfileClick = {},
                    courses = courses,
                    onSelectBonusCourse = { launchedCourse = it }
                )
            }
        }

        compose.waitUntil(10_000) {
            try {
                compose.onNodeWithTag(bonusTag).assertIsDisplayed()
                true
            } catch (_: Throwable) {
                false
            }
        }
        compose.onNodeWithTag(bonusTag).assertIsEnabled().performClick()
        compose.onNodeWithText("STARTA SLUMPBANA").assertIsDisplayed().performClick()
        assertEquals(geoCourse.id, launchedCourse?.id)
    }
}
