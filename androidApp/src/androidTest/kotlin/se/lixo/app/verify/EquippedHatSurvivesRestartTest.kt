package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.local.ProfileStore
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.Rarity
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createAndroidProfileStore
import se.lixo.app.screenshots.FakeCloudGateway
import se.lixo.app.ui.LixoApp
import se.lixo.app.ui.theme.LixoStrings

/**
 * Verifies bug 065 (doc/plans/065-starter-hat-overwrites-equipped-hat-on-start.md):
 * an equipped legendary hat stays equipped across cold starts when entering the map via
 * either the profile card or its "Spela" button.
 */
class EquippedHatSurvivesRestartTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var outDir: File
    private lateinit var ctx: android.content.Context
    private lateinit var store: ProfileStore

    companion object {
        private const val TEST_DB = "lixo_test_065.db"
    }

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ctx = instrumentation.targetContext
        AndroidPlatformContext.init(ctx)
        try {
            instrumentation.uiAutomation.executeShellCommand("appops set ${ctx.packageName} MANAGE_EXTERNAL_STORAGE allow")
            instrumentation.uiAutomation.executeShellCommand("appops set ${instrumentation.context.packageName} MANAGE_EXTERNAL_STORAGE allow")
        } catch (_: Throwable) {}
        val baseDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        outDir = File(baseDir, "lixo_screenshots/verify065").apply { mkdirs() }

        ctx.deleteDatabase(TEST_DB)
        store = createAndroidProfileStore(ctx, TEST_DB)
    }

    @After
    fun tearDown() {
        ctx.deleteDatabase(TEST_DB)
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun newRepo() =
        LixoRepository(
            FakeCloudGateway(),
            lexiconCache = null,
            isDebugBuild = false,
            profileStore = store,
            content = TestContent.repository
        )

    @Test
    fun legendaryHat_staysEquipped_afterColdStartAndEnteringProfile() {
        val legendaryHatId = TestContent.active.itemsById.values
            .first { it.rarity == Rarity.LEGENDARY && it.slot == EquipmentSlot.HAT }
            .id

        runBlocking {
            store.saveUnlockedItem(legendaryHatId, "REWARD")
            store.saveProfile(
                ChildProfile(
                    id = "p_065",
                    displayName = "Ella",
                    ageYears = 8,
                    tutorialCompleted = true,
                    appearance = AvatarAppearance(
                        equipped = mapOf(EquipmentSlot.HAT to legendaryHatId)
                    )
                )
            )
            store.saveActiveProfileId("p_065")
        }

        val repoA = newRepo()
        var repo by mutableStateOf(repoA)
        compose.setContent { key(repo) { LixoApp(repository = repo) } }
        compose.waitUntil(5_000) { repoA.profilesLoaded.value }
        compose.waitForIdle()

        // 1. Tap the profile card to enter the map.
        compose.onNodeWithText(LixoStrings.PROFILE_SELECT_TITLE).assertExists()
        compose.onNodeWithText("Ella").performClick()
        compose.waitForIdle()

        assertEquals(legendaryHatId, repoA.profiles.value.single().appearance.equipped[EquipmentSlot.HAT])
        compose.waitUntil(5_000) {
            runBlocking { store.loadProfiles() }.singleOrNull { it.id == "p_065" }
                ?.appearance?.equipped?.get(EquipmentSlot.HAT) == legendaryHatId
        }

        // 2. Cold start with a fresh repository, tap the "Spela" button on the profile card.
        val repoB = newRepo()
        repo = repoB
        compose.waitUntil(5_000) { repoB.profilesLoaded.value }
        compose.waitForIdle()

        compose.onNodeWithText(LixoStrings.PROFILE_SELECT_TITLE).assertExists()
        compose.onNodeWithText(LixoStrings.MAP_PLAY_LEVEL_BTN).performClick()
        compose.waitForIdle()

        assertEquals(legendaryHatId, repoB.profiles.value.single().appearance.equipped[EquipmentSlot.HAT])
        val persisted = runBlocking { store.loadProfiles() }.single { it.id == "p_065" }
        assertEquals(legendaryHatId, persisted.appearance.equipped[EquipmentSlot.HAT])

        shot("065_map_legendary_hat_kept")
    }
}
