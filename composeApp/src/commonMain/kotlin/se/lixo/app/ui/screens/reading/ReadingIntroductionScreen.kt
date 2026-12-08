package se.lixo.app.ui.screens.reading

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.ReadingMode
import se.lixo.app.platform.PlatformBackHandler
import se.lixo.app.platform.SpeechRecognitionEngine
import se.lixo.app.platform.SttEngineState
import se.lixo.app.platform.TextToSpeechEngine
import se.lixo.app.ui.components.reading.StoryWordText
import se.lixo.app.ui.theme.LixoAdaptive
import se.lixo.app.ui.theme.LixoButton
import se.lixo.app.ui.theme.LixoButtonVariant
import se.lixo.app.ui.theme.LixoCard
import se.lixo.app.ui.theme.LixoColors
import se.lixo.app.ui.theme.LixoIcon
import se.lixo.app.ui.theme.LixoIcons
import se.lixo.app.ui.theme.LixoProgressBar
import se.lixo.app.ui.theme.LixoStrings
import se.lixo.app.ui.theme.TtsIconButton
import se.lixo.app.ui.theme.dashedBorder

/**
 * Reading introduction, shown the first time a profile starts a reading level (doc/plans/088).
 *
 * The speech-recognition lifecycle deliberately mirrors [ReadingActivityScreen]:
 * - tapping "Starta med röst" only flips state synchronously (session + mode), so the prompt
 *   buttons leave composition immediately (no double-tap);
 * - a single [LaunchedEffect] keyed on the mode then requests the mic permission once, subscribes
 *   to [SpeechRecognitionEngine.recognizedTokens] *before* calling `startListening`, and falls back
 *   to manual reading when the permission is denied;
 * - STT is stopped when the session completes and cancelled on dispose / close / back.
 *
 * [onTutorialCompleted] is called when the player finishes or skips the introduction (which marks
 * the tutorial completed); [onCloseToMap] closes without marking it completed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingIntroductionScreen(
    profile: ChildProfile,
    alignmentEngine: ForcedAlignmentEngine,
    sttEngine: SpeechRecognitionEngine,
    ttsEngine: TextToSpeechEngine,
    showSwedishTtsButtons: Boolean,
    onTutorialCompleted: (ChildProfile) -> Unit,
    onCloseToMap: () -> Unit
) {
    var selectedMode by remember { mutableStateOf<ReadingMode?>(null) }
    var sessionState by remember {
        mutableStateOf(
            alignmentEngine.startSession(
                storyText = BalanceConfig.TUTORIAL_STORY_SV,
                mode = ReadingMode.AI_LISTENING,
                isTimedChallengeRequested = false
            )
        )
    }
    var millisSinceLastWordAdvance by remember { mutableLongStateOf(0L) }
    val sttState by sttEngine.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { sttEngine.cancelListening() }
    }

    PlatformBackHandler(enabled = true) {
        sttEngine.cancelListening()
        onCloseToMap()
    }

    LaunchedEffect(selectedMode) {
        if (selectedMode == ReadingMode.AI_LISTENING) {
            val granted = sttEngine.requestMicrophonePermission()
            if (!granted) {
                selectedMode = ReadingMode.MANUAL
                sessionState = alignmentEngine.startSession(
                    storyText = BalanceConfig.TUTORIAL_STORY_SV,
                    mode = ReadingMode.MANUAL,
                    isTimedChallengeRequested = false
                )
                return@LaunchedEffect
            }
            // Subscribe first (UNDISPATCHED: the collector is registered before launch returns),
            // so no recognized token emitted by startListening can be missed.
            launch(start = CoroutineStart.UNDISPATCHED) {
                sttEngine.recognizedTokens.collect { tokens ->
                    val prevIndex = sessionState.currentWordIndex
                    val prevCompleted = sessionState.words.count { it.isCompleted }
                    sessionState = alignmentEngine.processRecognizedTokens(sessionState, tokens)
                    if (sessionState.currentWordIndex > prevIndex ||
                        sessionState.words.count { it.isCompleted } > prevCompleted
                    ) {
                        millisSinceLastWordAdvance = 0L
                    }
                    sttEngine.updateExpectedPosition(sessionState.upcomingWordsForStt)
                }
            }
            // The permission prompt / engine initialization may have taken a while; don't count it as silence.
            millisSinceLastWordAdvance = 0L
            sttEngine.updateExpectedPosition(sessionState.upcomingWordsForStt)
            sttEngine.startListening(
                languageIso = "sv-SE",
                expectedWords = sessionState.sttExpectedWords
            )
            millisSinceLastWordAdvance = 0L
        }
    }

    LaunchedEffect(selectedMode, sessionState.isCompleted) {
        if (selectedMode != null && !sessionState.isCompleted) {
            while (!sessionState.isCompleted) {
                delay(250L)
                millisSinceLastWordAdvance += 250L
                sessionState = alignmentEngine.onTick(
                    state = sessionState,
                    deltaMillis = 250L,
                    millisSinceLastWordAdvance = millisSinceLastWordAdvance
                )
            }
        }
        if (selectedMode != null && sessionState.isCompleted) {
            sttEngine.stopListening()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LixoColors.Background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = LixoAdaptive.ReadingMaxWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        // Top bar: Close (X)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .testTag("reading_intro_close")
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        sttEngine.cancelListening()
                        onCloseToMap()
                    },
                contentAlignment = Alignment.Center
            ) {
                LixoIcon(
                    icon = LixoIcons.Close,
                    tint = LixoColors.TextSecondary,
                    size = 22.dp
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = LixoStrings.TUTORIAL_WELCOME_TITLE,
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.ExtraBold,
                color = LixoColors.TextPrimary
            )
            if (showSwedishTtsButtons) {
                Spacer(Modifier.width(10.dp))
                TtsIconButton(
                    textToSpeak = LixoStrings.TUTORIAL_MIC_PROMPT,
                    ttsEngine = ttsEngine
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (selectedMode == null) {
            Text(
                text = LixoStrings.TUTORIAL_MIC_PROMPT,
                style = MaterialTheme.typography.bodyLarge,
                color = LixoColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(Modifier.height(32.dp))

            LixoButton(
                // Synchronous on purpose: the permission request + startListening live in the
                // single LaunchedEffect(selectedMode) above, never in onClick.
                onClick = {
                    sessionState = alignmentEngine.startSession(
                        storyText = BalanceConfig.TUTORIAL_STORY_SV,
                        mode = ReadingMode.AI_LISTENING,
                        isTimedChallengeRequested = false
                    )
                    selectedMode = ReadingMode.AI_LISTENING
                },
                variant = LixoButtonVariant.PRIMARY,
                height = 52.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                LixoIcon(icon = LixoIcons.Mic, tint = Color.White, size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = LixoStrings.TUTORIAL_ALLOW_MIC_BTN.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }

            Spacer(Modifier.height(12.dp))

            LixoButton(
                onClick = {
                    selectedMode = ReadingMode.MANUAL
                    sessionState = alignmentEngine.startSession(
                        storyText = BalanceConfig.TUTORIAL_STORY_SV,
                        mode = ReadingMode.MANUAL,
                        isTimedChallengeRequested = false
                    )
                },
                variant = LixoButtonVariant.OUTLINE,
                height = 50.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = LixoStrings.TUTORIAL_MANUAL_FALLBACK_BTN,
                    style = MaterialTheme.typography.labelLarge,
                    color = LixoColors.Blue
                )
            }

            if (profile.tutorialSkippableByParent) {
                Spacer(Modifier.height(12.dp))
                LixoButton(
                    onClick = { onTutorialCompleted(profile) },
                    variant = LixoButtonVariant.GHOST,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = LixoStrings.TUTORIAL_SKIP_BTN,
                        style = MaterialTheme.typography.labelMedium,
                        color = LixoColors.TextMuted
                    )
                }
            }
        } else {
            LixoProgressBar(
                progress = sessionState.progressFraction,
                modifier = Modifier.padding(vertical = 12.dp)
            )

            Spacer(Modifier.height(16.dp))

            // Real-time word highlighting box
            LixoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(20.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    sessionState.words.forEachIndexed { idx, token ->
                        val isCurrent = idx == sessionState.currentWordIndex &&
                            sessionState.mode == ReadingMode.AI_LISTENING &&
                            !sessionState.isCompleted
                        val isYellowUnread = token.needsPractice && !token.isCompleted && !isCurrent
                        val isYellowRead = token.needsPractice && token.isCompleted
                        val (bg, border, fg) = when {
                            isCurrent -> Triple(LixoColors.BlueTint, LixoColors.Blue, LixoColors.Blue)
                            isYellowUnread -> Triple(LixoColors.GoldTint, LixoColors.Gold, LixoColors.GoldLip)
                            isYellowRead -> Triple(LixoColors.GoldTint, Color.Transparent, LixoColors.GoldLip)
                            token.isCompleted -> Triple(LixoColors.GreenTint, LixoColors.GreenLip, LixoColors.GreenLip)
                            else -> Triple(Color.Transparent, Color.Transparent, LixoColors.TextPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .testTag("reading_word_$idx")
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .then(
                                    when {
                                        isYellowUnread -> Modifier.dashedBorder(border, 8.dp)
                                        isCurrent -> Modifier.border(1.5.dp, border, RoundedCornerShape(8.dp))
                                        else -> Modifier
                                    }
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            StoryWordText(
                                text = token.displayText,
                                isEmphasized = isCurrent,
                                color = fg
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            if (!sessionState.isCompleted) {
                if (sessionState.isAwaitingUnreadWords) {
                    LixoCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = LixoColors.GoldTint,
                        borderColor = LixoColors.GoldLip,
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LixoIcon(icon = LixoIcons.Star, tint = LixoColors.GoldLip, size = 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = LixoStrings.READING_READ_YELLOW_WORDS,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = LixoColors.TextPrimary
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    LixoButton(
                        onClick = {
                            sessionState = alignmentEngine.finishWithUnreadWords(sessionState)
                        },
                        variant = LixoButtonVariant.PRIMARY,
                        height = 52.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = LixoStrings.READING_CONTINUE_WITH_YELLOW_BTN.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                } else if (selectedMode == ReadingMode.AI_LISTENING) {
                    // Same real AI controls as ReadingActivityScreen: countdown bubble, then the
                    // "Jag har läst klart" fallback when the last word was missed.
                    val showFinishButton = alignmentEngine.isAiFinishButtonVisible(sessionState)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = showFinishButton,
                            transitionSpec = {
                                (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)))
                                    .togetherWith(
                                        fadeOut(tween(150)) + scaleOut(targetScale = 0.92f, animationSpec = tween(150))
                                    )
                                    .using(SizeTransform(clip = false))
                            },
                            label = "intro_ai_reading_countdown_or_finish"
                        ) { readyToFinish ->
                            if (readyToFinish) {
                                LixoButton(
                                    onClick = {
                                        sessionState = alignmentEngine.creditMissedLastWord(sessionState)
                                        millisSinceLastWordAdvance = 0L
                                    },
                                    variant = LixoButtonVariant.OUTLINE,
                                    height = 46.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = LixoStrings.READING_LAST_WORD_MISSED_BTN,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LixoColors.Blue
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .testTag("reading_ai_countdown_bubble")
                                        .semantics(mergeDescendants = true) {}
                                        .clip(CircleShape)
                                        .background(LixoColors.TextPrimary.copy(alpha = 0.05f))
                                        .border(1.dp, LixoColors.Border.copy(alpha = 0.55f), CircleShape)
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = LixoStrings.readingAiFallbackCountdown(sessionState.aiFallbackRemainingSeconds),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LixoColors.TextMuted.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }

                    // Never leave the child stuck on a device without working speech recognition.
                    if (sttState == SttEngineState.ERROR_ENGINE_UNAVAILABLE ||
                        sttState == SttEngineState.ERROR_MIC_PERMISSION_DENIED
                    ) {
                        Spacer(Modifier.height(12.dp))
                        LixoButton(
                            onClick = {
                                sttEngine.cancelListening()
                                selectedMode = ReadingMode.MANUAL
                                sessionState = alignmentEngine.startSession(
                                    storyText = BalanceConfig.TUTORIAL_STORY_SV,
                                    mode = ReadingMode.MANUAL,
                                    isTimedChallengeRequested = false
                                )
                            },
                            variant = LixoButtonVariant.OUTLINE,
                            height = 50.dp,
                            modifier = Modifier
                                .testTag("reading_intro_manual_fallback")
                                .fillMaxWidth()
                        ) {
                            Text(
                                text = LixoStrings.TUTORIAL_MANUAL_FALLBACK_BTN,
                                style = MaterialTheme.typography.labelLarge,
                                color = LixoColors.Blue
                            )
                        }
                    }
                } else {
                    LixoButton(
                        onClick = {
                            sessionState = alignmentEngine.tryCompleteManualReading(sessionState)
                        },
                        enabled = sessionState.isManualCompleteButtonEnabled,
                        variant = LixoButtonVariant.PRIMARY,
                        height = 52.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val label = if (sessionState.isManualCompleteButtonEnabled) {
                            LixoStrings.READING_MANUAL_DONE_BTN.uppercase()
                        } else {
                            "${LixoStrings.READING_MANUAL_CHARGING_LABEL} (${sessionState.manualModeRemainingSeconds}s)"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            } else {
                // Introduction completed celebration
                LixoCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = LixoColors.Green,
                    backgroundColor = LixoColors.GreenTint,
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.Center) {
                            for (i in 1..3) {
                                LixoIcon(
                                    icon = LixoIcons.Star,
                                    tint = LixoColors.Gold,
                                    size = 36.dp,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = LixoStrings.TUTORIAL_REWARD_BANNER,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = LixoColors.GreenLip,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        LixoButton(
                            onClick = { onTutorialCompleted(profile) },
                            variant = LixoButtonVariant.PRIMARY,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = LixoStrings.TUTORIAL_CONTINUE_TO_READING_BTN.uppercase(),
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
