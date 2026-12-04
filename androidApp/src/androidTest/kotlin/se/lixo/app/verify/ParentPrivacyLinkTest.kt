package se.lixo.app.verify

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.remote.fake.FakeFriendCloud
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createAndroidProfileStore
import se.lixo.app.screenshots.FakeCloudGateway
import se.lixo.app.ui.screens.parent.ParentGateAndDashboardScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies doc/plans/085: the Parent Dashboard GDPR card renders a privacy policy link button
 * that opens https://lixo-fd45d.web.app/privacy via [LocalUriHandler].
 */
class ParentPrivacyLinkTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var outDir: File
    private lateinit var ctx: Context

    companion object {
        private const val TEST_DB = "lixo_test_085.db"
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

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "085_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun parentDashboard_gdprCard_opensPrivacyPolicyUrl() {
        val repo = LixoRepository(
            FakeCloudGateway(),
            friendCloud = FakeFriendCloud("uid_parent_085"),
            lexiconCache = null,
            isDebugBuild = false,
            profileStore = createAndroidProfileStore(ctx, TEST_DB),
            content = TestContent.repository
        )
        compose.waitUntil(5_000) { repo.profilesLoaded.value }
        compose.runOnUiThread { repo.createProfile("Saga", 8) }
        compose.waitForIdle()

        val openedUris = mutableListOf<String>()
        val recordingUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUris += uri
            }
        }

        compose.setContent {
            val profiles by repo.profiles.collectAsState()
            val activeProfileId by repo.activeProfileId.collectAsState()
            val content by repo.content.active.collectAsState()
            val friendsByProfile by repo.friendsByProfile.collectAsState()
            val privacySettings by repo.privacySettings.collectAsState()
            val activeProfile = profiles.find { it.id == activeProfileId } ?: profiles.firstOrNull()
            if (activeProfile != null) {
                LixoTheme {
                    CompositionLocalProvider(LocalUriHandler provides recordingUriHandler) {
                        ParentGateAndDashboardScreen(
                            profiles = profiles,
                            activeProfile = activeProfile,
                            content = content,
                            dailyActivity = emptyMap(),
                            struggledWords = emptyList(),
                            mathErrors = emptyList(),
                            friends = friendsByProfile[activeProfile.id].orEmpty(),
                            privacySettings = privacySettings,
                            mathEngine = MathEngine(),
                            onSelectProfile = { repo.selectProfile(it.id) },
                            onUpdateProfileGoalsAndSettings = { repo.updateProfile(it) },
                            onRenameProfile = { id, n -> repo.renameProfile(id, n) },
                            onRemoveFriend = { repo.removeFriend(it) },
                            onConnectOptionalEmailAccount = { _, _ -> Result.failure(UnsupportedOperationException()) },
                            onSwitchToLocalOnly = {},
                            onDeleteCloudAccount = { Result.failure(UnsupportedOperationException()) },
                            onToggleCrashlyticsConsent = {}
                        )
                    }
                }
            }
        }

        // Unlock the parental math gate (challengeSeed = 7)
        val answer = MathEngine().generateParentGateChallenge(7).second.toString()
        compose.onNodeWithText(LixoStrings.PARENT_GATE_INPUT_LABEL).performTextInput(answer)
        compose.onNodeWithText(LixoStrings.PARENT_GATE_OPEN_BTN).performClick()
        compose.waitForIdle()

        val privacyBtn = compose.onNodeWithTag("parent_privacy_policy_button")
        privacyBtn.performScrollTo()
        privacyBtn.assertIsDisplayed()
        privacyBtn.assertTextEquals(LixoStrings.PARENT_PRIVACY_POLICY_BTN)
        shot("parent_privacy_link")

        privacyBtn.performClick()
        compose.waitForIdle()

        assertEquals(listOf("https://lixo-fd45d.web.app/privacy"), openedUris)
    }
}
