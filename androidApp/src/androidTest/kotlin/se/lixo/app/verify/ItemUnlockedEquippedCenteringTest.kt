package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.ui.components.celebration.ItemUnlockedDialog
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

/**
 * Verifies bug 068 (doc/plans/068-item-unlocked-equipped-centering.md):
 * after tapping "TA PÅ NU", the confirmation state ("Påtagen!") keeps the entire dialog
 * content horizontally centered inside the card instead of collapsing to the left edge.
 */
class ItemUnlockedEquippedCenteringTest {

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
        outDir = File(baseDir, "lixo_screenshots/verify068").apply { mkdirs() }
    }

    private fun shot(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun equippedConfirmation_keepsDialogContentHorizontallyCentered() {
        val content = TestContent.active
        val item = content.items.first()

        compose.setContent {
            LixoTheme {
                Box(Modifier.fillMaxSize()) {
                    ItemUnlockedDialog(
                        content = content,
                        item = item,
                        onEquipNow = {},
                        onClose = {}
                    )
                }
            }
        }
        compose.waitForIdle()

        val rootCenterX = compose.onRoot().getUnclippedBoundsInRoot().let { (it.left + it.right) / 2f }

        // Pause clock so the confirmation state stays visible while we measure and screenshot.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(LixoStrings.EQUIP_NOW_BTN.uppercase()).performClick()
        compose.mainClock.advanceTimeBy(450L)

        compose.onNodeWithText(LixoStrings.EQUIPPED_CONFIRM).assertExists()

        val titleBounds = compose.onNodeWithText(LixoStrings.ITEM_UNLOCKED_TITLE).getUnclippedBoundsInRoot()
        val titleCenterX = (titleBounds.left + titleBounds.right) / 2f
        val titleDeltaDp = abs(titleCenterX.value - rootCenterX.value)
        assertTrue(
            "Title should be horizontally centered (delta=${titleDeltaDp}dp, titleCenterX=$titleCenterX, rootCenterX=$rootCenterX)",
            titleDeltaDp <= 2f
        )

        val confirmBounds = compose.onNodeWithText(LixoStrings.EQUIPPED_CONFIRM).getUnclippedBoundsInRoot()
        val confirmCenterX = (confirmBounds.left + confirmBounds.right) / 2f
        // Confirmation text sits beside the 28dp check icon + 8dp spacer, so its center is slightly right of card center (~18dp),
        // whereas the buggy left-aligned column shifted the whole block ~70+dp left.
        val confirmDeltaDp = abs((confirmCenterX - 18.dp).value - rootCenterX.value)
        assertTrue(
            "Confirmation row should be horizontally centered (delta=${confirmDeltaDp}dp, confirmCenterX=$confirmCenterX, rootCenterX=$rootCenterX)",
            confirmDeltaDp <= 4f
        )

        shot("verify_068_equipped_centered")
    }
}
