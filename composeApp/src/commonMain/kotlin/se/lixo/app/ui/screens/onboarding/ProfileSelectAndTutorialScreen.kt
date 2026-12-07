package se.lixo.app.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.isProfileNameTaken
import se.lixo.app.domain.content.ActiveContent
import se.lixo.app.platform.TextToSpeechEngine
import se.lixo.app.ui.components.avatar.AvatarViewport
import se.lixo.app.ui.theme.LixoButton
import se.lixo.app.ui.theme.LixoButtonVariant
import se.lixo.app.ui.theme.LixoAdaptive
import se.lixo.app.ui.theme.LixoCard
import se.lixo.app.ui.theme.LixoColors
import se.lixo.app.ui.theme.LixoIcon
import se.lixo.app.ui.theme.LixoIcons
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.StatPill
import se.lixo.app.ui.theme.TtsIconButton

/**
 * Duolingo-styled Onboarding & Profile Selection:
 * - Crisp centered title and subtitle.
 * - Profile cards with avatar, stats, and 3D lip.
 * - Simple "+ Ny profil" card.
 * - [onEnterMap] enters the map for the chosen profile. The reading introduction no longer lives
 *   here: it runs the first time a profile starts a reading level (doc/plans/088,
 *   `ReadingIntroductionScreen`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSelectAndTutorialScreen(
    profiles: List<ChildProfile>,
    activeProfile: ChildProfile,
    content: ActiveContent,
    ttsEngine: TextToSpeechEngine,
    showSwedishTtsButtons: Boolean,
    onSelectProfile: (ChildProfile) -> Unit,
    onCreateSiblingProfile: (String) -> Unit,
    onEnterMap: (ChildProfile) -> Unit
) {
    var showCreateSiblingForm by remember { mutableStateOf(false) }
    var newSiblingName by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LixoColors.Background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = LixoAdaptive.FormMaxWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
        Spacer(Modifier.height(16.dp))

        // Title & Speaker
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = LixoStrings.PROFILE_SELECT_TITLE,
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.ExtraBold,
                color = LixoColors.TextPrimary
            )
            if (showSwedishTtsButtons) {
                Spacer(Modifier.width(12.dp))
                TtsIconButton(
                    textToSpeak = LixoStrings.PROFILE_SELECT_TITLE,
                    ttsEngine = ttsEngine
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = LixoStrings.PROFILE_TAP_TO_START,
            style = MaterialTheme.typography.bodyLarge,
            color = LixoColors.TextSecondary
        )

        Spacer(Modifier.height(32.dp))

        // Profile Cards
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            profiles.forEach { profile ->
                val isSelected = profile.id == activeProfile.id
                LixoCard(
                    modifier = Modifier.fillMaxWidth(),
                    selected = isSelected,
                    cornerRadius = 20.dp,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    onClick = {
                        onSelectProfile(profile)
                        onEnterMap(profile)
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(LixoColors.Surface),
                            contentAlignment = Alignment.Center
                        ) {
                            AvatarViewport(
                                content = content,
                                appearance = profile.appearance,
                                modifier = Modifier.size(100.dp),
                                interactiveRotation = false
                            )
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = LixoColors.TextPrimary
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatPill(
                                    icon = LixoIcons.Star,
                                    value = "${profile.totalStars}",
                                    tint = LixoColors.GoldLip
                                )
                                StatPill(
                                    icon = LixoIcons.Flame,
                                    value = "${profile.currentStreakDays}",
                                    tint = LixoColors.Orange
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            LixoButton(
                                onClick = {
                                onSelectProfile(profile)
                                onEnterMap(profile)
                            },
                                variant = LixoButtonVariant.PRIMARY,
                                height = 40.dp,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = LixoStrings.MAP_PLAY_LEVEL_BTN,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }

                        LixoIcon(
                            icon = LixoIcons.Check,
                            tint = if (isSelected) LixoColors.Blue else Color.Transparent,
                            size = 24.dp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Add Sibling Card
        if (!showCreateSiblingForm) {
            LixoButton(
                onClick = { showCreateSiblingForm = true },
                variant = LixoButtonVariant.OUTLINE,
                height = 50.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                LixoIcon(icon = LixoIcons.Plus, tint = LixoColors.Blue, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = LixoStrings.PROFILE_ADD_SIBLING.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = LixoColors.Blue
                )
            }
        } else {
            LixoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp
            ) {
                Column {
                    val nameTaken = isProfileNameTaken(profiles, newSiblingName)
                    ProfileNameForm(
                        name = newSiblingName,
                        onNameChange = { newSiblingName = it },
                        errorText = if (nameTaken) LixoStrings.PROFILE_NAME_TAKEN else null
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LixoButton(
                            onClick = { showCreateSiblingForm = false },
                            variant = LixoButtonVariant.GHOST,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Avbryt", style = MaterialTheme.typography.labelLarge)
                        }
                        LixoButton(
                            onClick = {
                                if (newSiblingName.isNotBlank() && !nameTaken) {
                                    onCreateSiblingProfile(newSiblingName)
                                    newSiblingName = ""
                                    showCreateSiblingForm = false
                                }
                            },
                            enabled = newSiblingName.isNotBlank() && !nameTaken,
                            variant = LixoButtonVariant.PRIMARY,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = LixoStrings.PROFILE_CREATE_BTN,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
