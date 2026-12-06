package se.lixo.app.verify

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.local.FriendRemovalTombstone
import se.lixo.app.data.local.ProfileStore
import se.lixo.app.data.remote.fake.FakeFriendCloud
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.FriendProfile
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.social.Nickname
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createAndroidProfileStore
import se.lixo.app.screenshots.FakeCloudGateway
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.screens.parent.ParentGateAndDashboardScreen
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies doc/plans/086: the parent deletes a child profile (with confirmation) from the real
 * [ParentGateAndDashboardScreen], against a real [LixoRepository] on a Room DB. Deleting the last
 * profile returns the full [LixoApp] to first-profile setup.
 */
class ParentDeleteProfileTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var outDir: File
    private lateinit var ctx: Context

    companion object {
        private const val TEST_DB = "lixo_test_086.db"
        private const val ELLA = "profile_ella_086"
        private const val OLLE = "profile_olle_086"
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
        val node = if (compose.onAllNodes(isRoot()).fetchSemanticsNodes().size > 1) compose.onNode(isDialog()) else compose.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(outDir, "086_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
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

    private fun profile(id: String, name: String, createdAt: Long) = ChildProfile(
        id = id,
        displayName = name,
        tutorialCompleted = true,
        createdAtEpochMillis = createdAt,
        updatedAtEpochMillis = createdAt
    )

    /** Seeds one row of every per-profile kind for [id], straight into Room, before the repo exists. */
    private fun seedProfile(store: ProfileStore, id: String, name: String, createdAt: Long) = runBlocking {
        store.saveProfile(profile(id, name, createdAt))
        store.saveLevelProgress(LevelProgress(id, "level_1", 1, 3, false, 30, 40))
        store.saveDailyActivity(DailyActivityRecord(id, "2026-11-27", readingSecondsCompleted = 60))
        store.saveStruggledWord(StruggledWordLog("sw_$id", id, "korallrev", "ko-rall-rev", "level_1", 2, 1L))
        store.saveMathError(MathErrorLog("me_$id", id, MathProblemType.ADDITION, "5 + 7", 1, 0, 1L))
        store.saveFriend(id, FriendProfile("friend_$id", "card_$id", Nickname(1, 1, 1), AvatarAppearance()))
        store.saveFriendRemovalTombstone(FriendRemovalTombstone(id, "gone_$id", "mycard_$id", "gonecard_$id", 1L))
    }

    private fun hasRows(store: ProfileStore, id: String): Boolean = runBlocking {
        store.loadProfiles().any { it.id == id } ||
            store.loadLevelProgress().any { it.profileId == id } ||
            store.loadDailyActivity().any { it.profileId == id } ||
            store.loadStruggledWords().any { it.profileId == id } ||
            store.loadMathErrors().any { it.profileId == id } ||
            store.loadFriends().containsKey(id) && store.loadFriends().getValue(id).isNotEmpty() ||
            store.loadFriendRemovalTombstones().any { it.profileId == id }
    }

    private fun seedTwoProfiles() {
        val store = openStore()
        seedProfile(store, ELLA, "Ella", 1000L)
        seedProfile(store, OLLE, "Olle", 2000L)
        runBlocking {
            store.saveUnlockedItem("item_shared_086", "REWARD")
            store.saveActiveProfileId(OLLE)
        }
    }

    @Composable
    private fun DeleteTestHost(repo: LixoRepository) {
        val profiles by repo.profiles.collectAsState()
        val activeProfileId by repo.activeProfileId.collectAsState()
        val content by repo.content.active.collectAsState()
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
                onDeleteProfile = { repo.deleteProfile(it) }
            )
        }
    }

    private fun unlockGate() {
        val answer = MathEngine().generateParentGateChallenge(7).second.toString()
        compose.onNodeWithText(LixoStrings.PARENT_GATE_INPUT_LABEL).performTextInput(answer)
        compose.onNodeWithText(LixoStrings.PARENT_GATE_OPEN_BTN).performClick()
        compose.waitForIdle()
    }

    private fun openDeleteDialog(name: String) {
        compose.onNodeWithTag("parent_delete_profile").performScrollTo()
        compose.onNodeWithText(LixoStrings.parentDeleteProfileBtn(name)).assertExists()
        compose.onNodeWithTag("parent_delete_profile").performClick()
        compose.waitForIdle()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExists() = assertExists()

    @Test
    fun deleteSibling_removesAllLocalDataAndSwitchesToSibling() {
        seedTwoProfiles()
        val repo = newRepo("uid_086_sibling")
        compose.waitUntil(5_000) { repo.profilesLoaded.value }
        assertEquals(OLLE, repo.activeProfileId.value)

        compose.setContent { DeleteTestHost(repo) }
        compose.waitForIdle()
        unlockGate()

        openDeleteDialog("Olle")
        compose.onNodeWithText(LixoStrings.parentDeleteProfileConfirmTitle("Olle")).assertExists()
        compose.onNodeWithText(LixoStrings.parentDeleteProfileConfirmBody("Olle", false)).assertExists()
        shot("confirm_sibling")

        compose.onNodeWithTag("parent_delete_confirm").performClick()
        compose.waitForIdle()

        compose.onAllNodesWithText("Olle").assertCountEquals(0)
        // Sibling chip + name card.
        compose.onAllNodesWithText("Ella").assertCountEquals(2)
        compose.onNodeWithTag("parent_delete_status").performScrollTo().assertTextEquals(LixoStrings.parentProfileDeleted("Olle"))
        shot("after_delete_sibling")

        compose.waitUntil(5_000) { !hasRows(openStore(), OLLE) && runBlocking { openStore().loadActiveProfileId() } == ELLA }
        val store = openStore()
        assertFalse(hasRows(store, OLLE))
        assertTrue(hasRows(store, ELLA))
        assertEquals(ELLA, runBlocking { store.loadActiveProfileId() })
        assertEquals(setOf("item_shared_086"), runBlocking { store.loadUnlockedItemIds() })

        val repo2 = newRepo("uid_086_sibling_2")
        compose.waitUntil(5_000) { repo2.profilesLoaded.value }
        assertEquals(listOf(ELLA), repo2.profiles.value.map { it.id })
        assertEquals(ELLA, repo2.activeProfileId.value)
    }

    @Test
    fun cancelDelete_keepsProfileAndData() {
        seedTwoProfiles()
        val repo = newRepo("uid_086_cancel")
        compose.waitUntil(5_000) { repo.profilesLoaded.value }

        compose.setContent { DeleteTestHost(repo) }
        compose.waitForIdle()
        unlockGate()

        openDeleteDialog("Olle")
        compose.onNodeWithTag("parent_delete_cancel").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("parent_delete_confirm").assertDoesNotExist()
        compose.onNodeWithText("Ella").assertExists()
        compose.onAllNodesWithText("Olle").assertCountEquals(2)
        assertEquals(2, repo.profiles.value.size)

        val store = openStore()
        assertTrue(hasRows(store, OLLE))
        assertTrue(hasRows(store, ELLA))
    }

    @Test
    fun deleteLastProfile_returnsToFirstProfileSetup() {
        val seedStore = openStore()
        seedProfile(seedStore, ELLA, "Ella", 1000L)
        runBlocking {
            seedStore.saveUnlockedItem("item_shared_086", "REWARD")
            seedStore.saveActiveProfileId(ELLA)
        }
        val repoA = newRepo("uid_086_last")
        var repo by mutableStateOf<LixoRepository>(repoA)
        compose.setContent { key(repo) { LixoApp(repository = repo) } }
        compose.waitUntil(5_000) { repoA.profilesLoaded.value }
        compose.waitForIdle()

        compose.onNodeWithText(LixoStrings.MAP_PLAY_LEVEL_BTN).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(LixoStrings.NAV_PARENT_SETTINGS).performClick()
        compose.waitForIdle()
        unlockGate()

        openDeleteDialog("Ella")
        compose.onNodeWithText(LixoStrings.parentDeleteProfileConfirmBody("Ella", true)).assertExists()
        shot("confirm_last")

        compose.onNodeWithTag("parent_delete_confirm").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(LixoStrings.FIRST_PROFILE_TITLE).assertExists()
        shot("first_profile_setup")

        compose.waitUntil(5_000) {
            val s = openStore()
            runBlocking {
                s.loadProfiles().isEmpty() && s.loadActiveProfileId() == null && s.loadUnlockedItemIds().isEmpty()
            }
        }
        assertNull(runBlocking { openStore().loadActiveProfileId() })

        val repoB = newRepo("uid_086_last_2")
        repo = repoB
        compose.waitUntil(5_000) { repoB.profilesLoaded.value }
        compose.waitForIdle()
        compose.onNodeWithText(LixoStrings.FIRST_PROFILE_TITLE).assertExists()
    }
}
