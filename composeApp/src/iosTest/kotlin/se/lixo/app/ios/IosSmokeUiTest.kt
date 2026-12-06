package se.lixo.app.ios

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.theme.LixoStrings
import kotlin.test.Test

/**
 * Smoke tests over the real [LixoApp], real platform STT/TTS engines, and the real bundled
 * content. Never taps [LixoStrings.TUTORIAL_ALLOW_MIC_BTN]: that would trigger an on-device mic
 * permission prompt, and the iosTest binary has no usage-description strings, so the OS aborts
 * the process (TCC) rather than showing the prompt.
 */
@OptIn(ExperimentalTestApi::class)
class IosSmokeUiTest {

    @Test
    fun releaseRepo_showsFirstProfileSetup() = runComposeUiTest {
        val repo = iosRepo()
        setContent { LixoApp(repository = repo) }
        waitForIdle()

        onNodeWithText(LixoStrings.FIRST_PROFILE_TITLE).assertExists()
        onNodeWithText(LixoStrings.FIRST_PROFILE_SUBTITLE).assertExists()
    }

    @Test
    fun createProfile_landsOnMap() = runComposeUiTest {
        val repo = iosRepo()
        setContent { LixoApp(repository = repo) }
        waitForIdle()

        onNode(hasSetTextAction()).performTextInput("Ella")
        onNodeWithText("7").performClick()
        onNodeWithText(LixoStrings.PROFILE_CREATE_BTN).assertIsEnabled().performClick()
        waitForIdle()

        // doc/plans/088: the reading introduction runs on the first reading level, not on first open.
        onNodeWithText(LixoStrings.NAV_LEARN).assertExists()
        onNodeWithText(LixoStrings.WORLD_SWEDISH_TITLE).assertExists()
        onNodeWithText(LixoStrings.TUTORIAL_WELCOME_TITLE).assertDoesNotExist()
    }
}
