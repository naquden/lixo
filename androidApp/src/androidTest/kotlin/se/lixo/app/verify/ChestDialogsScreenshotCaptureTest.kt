package se.lixo.app.verify

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.RewardSource
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.TextToSpeechEngine
import se.lixo.app.ui.components.celebration.AvatarUnlockedDialog
import se.lixo.app.ui.components.celebration.ChestRevealStage
import se.lixo.app.ui.components.celebration.FlitChestMeter
import se.lixo.app.ui.components.celebration.ItemUnlockedDialog
import se.lixo.app.ui.components.celebration.LevelCompleteCard
import se.lixo.app.ui.components.celebration.NextChallengeDialog
import se.lixo.app.ui.components.celebration.REWARD_CHEST_TAG
import se.lixo.app.ui.theme.LixoBottomSheet
import se.lixo.app.ui.theme.LixoButton
import se.lixo.app.ui.theme.LixoButtonVariant
import se.lixo.app.ui.theme.LixoColors
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.LixoTheme

class ChestDialogsScreenshotCaptureTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var outDir: File

    private class NoOpTts : TextToSpeechEngine {
        override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true)
        override val isSpeaking: StateFlow<Boolean> = MutableStateFlow(false)
        override fun speak(text: String, languageIso: String, speechRate: Float) {}
        override fun stop() {}
    }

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
        outDir = File(baseDir, "chest_dialogs").apply { mkdirs() }
    }

    private fun shot(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun test01_chestWaitingClosed() {
        val content = TestContent.active
        val rareItem = content.standardPoolByRarity.getValue(Rarity.RARE).first()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LixoTheme {
                ChestRevealStage(
                    content = content,
                    item = rareItem,
                    source = RewardSource.FLITKISTA,
                    labelDetailSv = null,
                    onOpened = {},
                    onFinished = {}
                )
            }
        }
        compose.mainClock.advanceTimeBy(300)
        shot("01_chest_waiting_closed")
    }

    @Test
    fun test02_chestRevealOpened() {
        val content = TestContent.active
        val rareItem = content.standardPoolByRarity.getValue(Rarity.RARE).first()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LixoTheme {
                ChestRevealStage(
                    content = content,
                    item = rareItem,
                    source = RewardSource.FLITKISTA,
                    labelDetailSv = null,
                    onOpened = {},
                    onFinished = {}
                )
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithTag(REWARD_CHEST_TAG).performClick()
        compose.mainClock.advanceTimeBy(1800)
        shot("02_chest_reveal_opened")
    }

    @Test
    fun test03_itemUnlockedDialog() {
        val content = TestContent.active
        val rareItem = content.standardPoolByRarity.getValue(Rarity.RARE).first()
        compose.setContent {
            LixoTheme {
                ItemUnlockedDialog(
                    content = content,
                    item = rareItem,
                    onEquipNow = {},
                    onClose = {}
                )
            }
        }
        compose.waitForIdle()
        shot("03_item_unlocked_dialog")
    }

    @Test
    fun test04_itemUnlockedEquippedConfirmation() {
        val content = TestContent.active
        val rareItem = content.standardPoolByRarity.getValue(Rarity.RARE).first()
        compose.setContent {
            LixoTheme {
                ItemUnlockedDialog(
                    content = content,
                    item = rareItem,
                    onEquipNow = {},
                    onClose = {}
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(LixoStrings.EQUIP_NOW_BTN, ignoreCase = true).performClick()
        Thread.sleep(400)
        shot("04_item_unlocked_equipped_confirmation")
    }

    @Test
    fun test05_nextChallengeDialog() {
        val content = TestContent.active
        val definitions = LixoRepository.buildSeedAchievements(content.dropRules.achievementRewards)
        val ach = definitions.first { it.action != null }
        compose.setContent {
            LixoTheme {
                NextChallengeDialog(
                    next = ach,
                    ttsEngine = NoOpTts(),
                    onClose = {}
                )
            }
        }
        compose.waitForIdle()
        shot("05_next_challenge_dialog")
    }

    @Test
    fun test06_avatarUnlockedDialog() {
        val content = TestContent.active
        val avatarId = content.avatarsOrdered.first().id
        compose.setContent {
            LixoTheme {
                AvatarUnlockedDialog(
                    content = content,
                    avatarId = avatarId,
                    onSwitchNow = {},
                    onClose = {}
                )
            }
        }
        compose.waitForIdle()
        shot("06_avatar_unlocked_dialog")
    }

    @Test
    fun test07_levelCompleteCard() {
        compose.setContent {
            LixoTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LixoColors.SkyBackgroundBottom)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LevelCompleteCard(
                        starsEarned = 3,
                        netNewStars = 3,
                        statsSuffix = "100%",
                        showDuplicateGiftNote = false,
                        showDuplicateChestNote = false,
                        onContinue = {}
                    )
                }
            }
        }
        Thread.sleep(1500)
        compose.waitForIdle()
        shot("07_level_complete_card")
    }

    @Test
    fun test08_flitkistaInfoSheet() {
        val content = TestContent.active
        compose.setContent {
            LixoTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                ) {
                    LixoBottomSheet(
                        visible = true,
                        onDismiss = {},
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FlitChestMeter(
                                halfPoints = 14,
                                thresholdHalf = content.dropRules.chestCostHalfPoints,
                                size = 56.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = LixoStrings.CHEST_METER_INFO_TITLE,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LixoColors.TextPrimary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = LixoStrings.CHEST_METER_INFO,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LixoColors.TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        LixoButton(
                            onClick = {},
                            variant = LixoButtonVariant.PRIMARY,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = LixoStrings.SHEET_CLOSE_BTN,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        shot("08_flitkista_info_sheet")
    }
}
