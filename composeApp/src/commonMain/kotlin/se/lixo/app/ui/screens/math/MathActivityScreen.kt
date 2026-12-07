package se.lixo.app.ui.screens.math

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import se.lixo.app.domain.content.CourseBonusCurriculum
import se.lixo.app.domain.content.EnglishChoices
import se.lixo.app.domain.content.GeographyChoices
import se.lixo.app.data.geo.WorldMapData
import se.lixo.app.data.geo.gridBounds
import se.lixo.app.domain.content.GeographyCountries
import se.lixo.app.domain.content.GeographyMapChoices
import se.lixo.app.domain.content.MapViewport
import se.lixo.app.domain.content.MathChoices
import se.lixo.app.domain.engine.LevelCompletionOutcome
import se.lixo.app.domain.engine.MathEngine
import se.lixo.app.domain.engine.MathProblemAttemptState
import se.lixo.app.domain.engine.MathSessionScoreResult
import se.lixo.app.domain.content.ActiveContent
import se.lixo.app.domain.content.ContentItem
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ENGLISH_VOCAB_PROMPT_PREFIX
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.TaskType
import se.lixo.app.platform.TextToSpeechEngine
import se.lixo.app.ui.components.celebration.CelebrationSequenceHost
import se.lixo.app.ui.components.celebration.FlitChestMeter
import se.lixo.app.ui.components.celebration.LevelCompleteCard
import se.lixo.app.ui.components.celebration.chestFillAnimation
import se.lixo.app.ui.components.celebration.chestMeterStartDelayMillis
import se.lixo.app.ui.components.geo.CountryMapFeedback
import se.lixo.app.ui.components.geo.CountryMapPicker
import se.lixo.app.ui.feedback.SfxCue
import se.lixo.app.ui.feedback.rememberLixoHaptics
import se.lixo.app.ui.theme.ChoiceCard
import se.lixo.app.ui.theme.FlagChoiceCard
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
import se.lixo.app.ui.theme.boundedAspectBoxMaxWidth
import se.lixo.app.ui.theme.classifyLixoWindow

/**
 * Duolingo-inspired Math & English Activity Screen:
 * - Clean progress bar and ghost close button at top.
 * - Prominent typography on white surfaces with crisp visual contrast.
 * - Choice tiles that select (blue) before confirmation.
 * - Bottom tactile feedback bar (Green = Correct, Red = Growth Mindset hint).
 */
const val MATH_CHOICE_TAG_PREFIX = "choice_"
const val MATH_TIMER_TAG = "math_timer"
const val MATH_PROMPT_TAG = "math_prompt"
const val MATH_FIRST_TRY_SUMMARY_TAG = "math_first_try_summary"

/** Spinner shown while the geography map course loads `world_map.json` (plan 079). */
const val MATH_MAP_LOADING_TAG = "math_map_loading"

private const val MATH_TIMER_TICK_MS = 100L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MathActivityScreen(
    level: CampaignLevel,
    task: HomeworkTask,
    mathEngine: MathEngine,
    ttsEngine: TextToSpeechEngine,
    showSwedishTtsButtons: Boolean,
    onLogMathError: (MathProblemType, String, Int, Int) -> Unit,
    onSolvedFirstTry: (MathProblemType, String) -> Unit = { _, _ -> },
    onFinishMathSession: (MathSessionScoreResult, Int) -> LevelCompletionOutcome,
    content: ActiveContent,
    onEquipItem: (ContentItem) -> Unit,
    onSelectAvatar: (String) -> Unit,
    onCloseToMap: () -> Unit,
    /** Seeds the shuffled math/English/geography answer order. Null (default) means a random seed per session; tests pass a fixed value. */
    choiceSeed: Long? = null
) {
    val isEnglishTask = task.type == TaskType.ENGLISH_VOCAB
    val isFlagTask = task.type == TaskType.GEOGRAPHY_FLAGS
    val isMapTask = task.type == TaskType.GEOGRAPHY_MAP
    val isGeographyTask = isFlagTask || isMapTask
    val problems = remember(task, choiceSeed) {
        val random = Random(choiceSeed ?: Random.nextLong())
        when {
            isEnglishTask -> {
                val choiceLists = EnglishChoices.buildForTask(task.englishItems, random)
                task.englishItems.mapIndexed { idx, item ->
                    se.lixo.app.domain.model.MathProblem(
                        id = item.id,
                        type = MathProblemType.WORD_PROBLEM,
                        promptSv = "$ENGLISH_VOCAB_PROMPT_PREFIX \"${item.englishWord}\"?\n(${item.simpleSentenceEn})",
                        promptEmphasisSv = item.englishWord,
                        correctAnswer = item.swedishTranslation,
                        choices = choiceLists[idx],
                        hintStep1Sv = "\"${item.simpleSentenceEn}\" = \"${item.simpleSentenceSv}\"",
                        hintStep2Sv = "\"${item.englishWord}\" betyder \"${item.swedishTranslation}\""
                    )
                }
            }
            isFlagTask -> GeographyChoices.buildProblems(task.flagQuestions, random)
            isMapTask -> GeographyMapChoices.buildProblems(task.mapQuestions)
            else -> MathChoices.shuffleForTask(task.mathProblems, random)
        }
    }

    // All flag questions were excluded as unsafe (plan 038); close back to the map instead of
    // letting an empty attempt list look "already solved" and auto-complete the level.
    if (isGeographyTask && problems.isEmpty()) {
        LaunchedEffect(task) { onCloseToMap() }
        Box(Modifier.fillMaxSize().background(LixoColors.Background))
        return
    }

    // Plan 079: the map is parsed once per process (a few hundred ms the first time), so show a
    // spinner and hold back the timer and the first question until it is there.
    var mapData by remember { mutableStateOf<WorldMapData?>(null) }
    var mapLoadFailed by remember { mutableStateOf(false) }
    if (isMapTask) {
        LaunchedEffect(Unit) {
            try {
                mapData = WorldMapData.load()
            } catch (e: Exception) {
                println("LixoMap: WARN could not load world_map.json: ${e.message}")
                mapLoadFailed = true
            }
        }
        if (mapLoadFailed) {
            LaunchedEffect(task) { onCloseToMap() }
        }
        if (mapData == null) {
            Box(
                modifier = Modifier.fillMaxSize().background(LixoColors.Background).testTag(MATH_MAP_LOADING_TAG),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = LixoColors.Blue)
            }
            return
        }
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    var attemptStates by remember(problems) {
        mutableStateOf(problems.map { MathProblemAttemptState(it) })
    }
    var elapsedMillis by remember { mutableLongStateOf(0L) }
    val elapsedSeconds by remember { derivedStateOf { (elapsedMillis / 1000L).toInt() } }
    var wrongChoices by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastCheckResult by remember { mutableStateOf<Boolean?>(null) }
    var completedResult by remember { mutableStateOf<Pair<MathSessionScoreResult, LevelCompletionOutcome>?>(null) }
    var celebrationSequenceFinished by remember { mutableStateOf(false) }

    val haptics = rememberLixoHaptics()
    val sheetBounce = remember { Animatable(1f) }
    LaunchedEffect(lastCheckResult) {
        if (lastCheckResult == true) {
            sheetBounce.snapTo(0.6f)
            sheetBounce.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
        }
    }

    val allSolved = attemptStates.all { it.isSolved }
    val currentAttempt = attemptStates.getOrNull(currentIndex)
    // 039: paused while the "Snyggt jobbat!" sheet waits for NÄSTA UPPGIFT. Not paused on a wrong answer.
    val awaitingNext = currentAttempt?.isSolved == true && !allSolved

    LaunchedEffect(allSolved, awaitingNext) {
        if (allSolved || awaitingNext) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            delay(MATH_TIMER_TICK_MS)
            val now = withFrameMillis { it }
            elapsedMillis += now - last
            last = now
        }
    }

    LaunchedEffect(allSolved) {
        if (allSolved && completedResult == null) {
            val score = mathEngine.evaluateMathSession(
                states = attemptStates,
                elapsedSeconds = elapsedSeconds,
                timeRequirementSeconds = level.timeRequirementSeconds,
                isTimedChallenge = true
            )
            val completion = onFinishMathSession(score, elapsedSeconds.coerceAtLeast(1))
            completedResult = score to completion
        }
    }

    val progress = if (attemptStates.isEmpty()) 1f else {
        attemptStates.count { it.isSolved }.toFloat() / attemptStates.size.toFloat()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(LixoColors.Background),
        contentAlignment = Alignment.TopCenter
    ) {
        val window = classifyLixoWindow(maxWidth, maxHeight)
        val viewportHeight = maxHeight
        val contentMaxWidth = if (window.isTabletLandscape) {
            LixoAdaptive.QuizLandscapeMaxWidth
        } else {
            LixoAdaptive.QuizPortraitMaxWidth
        }
        val isSheetVisible = currentAttempt != null && !allSolved && completedResult == null && lastCheckResult != null
        Column(
            modifier = Modifier
                .then(if (window.isTablet) Modifier.widthIn(max = contentMaxWidth) else Modifier)
                .fillMaxSize()
                .padding(bottom = if (isSheetVisible) 100.dp else 0.dp)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = window.screenHorizontalPadding,
                    vertical = if (window.isTablet) 20.dp else 16.dp
                )
        ) {
            // Top Bar: Ghost Close Button + Progress Bar + Timer Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { onCloseToMap() },
                    contentAlignment = Alignment.Center
                ) {
                    LixoIcon(
                        icon = LixoIcons.Close,
                        tint = LixoColors.TextSecondary,
                        size = 22.dp
                    )
                }
                Spacer(Modifier.width(12.dp))
                LixoProgressBar(
                    progress = progress,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .alpha(if (awaitingNext) 0.5f else 1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(LixoColors.Surface)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    LixoIcon(icon = LixoIcons.Timer, tint = LixoColors.Orange, size = 16.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${elapsedSeconds}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = LixoColors.Orange,
                        modifier = Modifier.testTag(MATH_TIMER_TAG)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            if (currentAttempt != null && !allSolved) {
                val problem = currentAttempt.problem

                // Category pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isEnglishTask) LixoStrings.ENGLISH_SECTION_TITLE
                        else LixoStrings.mathTypeName(problem.type).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = LixoColors.Blue
                    )
                    if (showSwedishTtsButtons) {
                        TtsIconButton(
                            textToSpeak = problem.promptSv,
                            ttsEngine = ttsEngine
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Problem Question Prompt (map questions also show the country's small flag, plan 079)
                val emphasizedPrompt = remember(problem.promptSv, problem.promptEmphasisSv) {
                    promptWithEmphasis(problem.promptSv, problem.promptEmphasisSv)
                }
                val promptFlag = if (problem.type == MathProblemType.MAP) {
                    GeographyCountries.find(problem.correctAnswer)
                } else {
                    null
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (emphasizedPrompt != null) {
                        Text(
                            text = emphasizedPrompt,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Normal,
                            color = LixoColors.TextPrimary,
                            modifier = Modifier.weight(1f).testTag(MATH_PROMPT_TAG)
                        )
                    } else {
                        Text(
                            text = problem.promptSv,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = LixoColors.TextPrimary,
                            modifier = Modifier.weight(1f).testTag(MATH_PROMPT_TAG)
                        )
                    }
                    if (promptFlag != null) {
                        Spacer(Modifier.width(12.dp))
                        Image(
                            painter = painterResource(promptFlag.flag),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .width(48.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, LixoColors.Border, RoundedCornerShape(6.dp))
                        )
                    }
                }

                val hasClock = problem.visualClockHour != null && problem.visualClockMinute != null
                val useLandscapeClockSplit = hasClock && window.isTabletLandscape

                // Visual Manipulative: Clock Face (portrait / phone)
                if (hasClock && !useLandscapeClockSplit) {
                    Spacer(Modifier.height(20.dp))
                    Box(
                        modifier = Modifier
                            .then(if (window.isTablet) Modifier.widthIn(max = 360.dp) else Modifier)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(18.dp))
                            .background(LixoColors.Surface)
                            .border(1.5.dp, LixoColors.Border, RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnalogClockFace(
                            hour = problem.visualClockHour!!,
                            minute = problem.visualClockMinute!!,
                            modifier = Modifier.size(if (window.isTablet) 184.dp else 150.dp)
                        )
                    }
                }

                // Visual Manipulative: Swedish Kronor
                if (problem.visualMoneyBreakdownKr.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        problem.visualMoneyBreakdownKr.forEach { kr ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (kr >= 20) LixoColors.PurpleTint else LixoColors.GoldTint)
                                    .border(
                                        1.5.dp,
                                        if (kr >= 20) LixoColors.PurpleLip else LixoColors.GoldLip,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "$kr kr",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (kr >= 20) LixoColors.PurpleLip else LixoColors.GoldLip
                                )
                            }
                        }
                    }
                }

                // Active Hints
                if (currentAttempt.activeHints.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    LixoCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = LixoColors.GoldTint,
                        borderColor = LixoColors.GoldLip,
                        cornerRadius = 14.dp,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LixoIcon(icon = LixoIcons.Bulb, tint = LixoColors.GoldLip, size = 18.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Ledtråd",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LixoColors.GoldLip
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            currentAttempt.activeHints.forEachIndexed { idx, hintText ->
                                Text(
                                    text = "${idx + 1}. $hintText",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LixoColors.TextPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Multiple Choice Answers
                val onChoiceSelected: (String) -> Unit = { choice ->
                    if (!currentAttempt.isSolved && choice !in wrongChoices) {
                        val (updatedState, isCorrect) = mathEngine.checkAnswer(currentAttempt, choice)
                        val copyList = attemptStates.toMutableList()
                        copyList[currentIndex] = updatedState
                        attemptStates = copyList
                        lastCheckResult = isCorrect

                        if (isCorrect) {
                            haptics.success(SfxCue.ANSWER_CORRECT)
                            if (updatedState.solvedOnFirstTry) {
                                onSolvedFirstTry(
                                    currentAttempt.problem.type,
                                    currentAttempt.problem.promptSv
                                )
                            } else if (updatedState.wrongAttempts > 0 || updatedState.hintsRevealed > 0) {
                                onLogMathError(
                                    currentAttempt.problem.type,
                                    currentAttempt.problem.promptSv,
                                    updatedState.wrongAttempts,
                                    updatedState.hintsRevealed
                                )
                            }
                        } else {
                            haptics.reject(SfxCue.ANSWER_WRONG)
                            wrongChoices = wrongChoices + choice
                        }
                    }
                }
                fun correctnessOf(choice: String): Boolean? = when {
                    currentAttempt.isSolved && choice == problem.correctAnswer -> true
                    choice in wrongChoices -> false
                    else -> null
                }

                val renderTextChoices: @Composable () -> Unit = {
                    if (window.isTablet) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            problem.choices.withIndex().chunked(2).forEach { row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Max),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEach { indexed ->
                                        ChoiceCard(
                                            text = indexed.value,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .testTag(MATH_CHOICE_TAG_PREFIX + indexed.index),
                                            isCorrect = correctnessOf(indexed.value),
                                            onClick = { onChoiceSelected(indexed.value) }
                                        )
                                    }
                                    if (row.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            problem.choices.forEachIndexed { index, choice ->
                                ChoiceCard(
                                    text = choice,
                                    modifier = Modifier.testTag(MATH_CHOICE_TAG_PREFIX + index),
                                    isCorrect = correctnessOf(choice),
                                    onClick = { onChoiceSelected(choice) }
                                )
                            }
                        }
                    }
                }

                val renderHintButton: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        LixoButton(
                            onClick = {
                                val copyList = attemptStates.toMutableList()
                                copyList[currentIndex] = mathEngine.requestHint(currentAttempt)
                                attemptStates = copyList
                            },
                            variant = LixoButtonVariant.GHOST
                        ) {
                            LixoIcon(icon = LixoIcons.Bulb, tint = LixoColors.Blue, size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = LixoStrings.MATH_HINT_BTN,
                                style = MaterialTheme.typography.labelMedium,
                                color = LixoColors.Blue
                            )
                        }
                    }
                }

                if (problem.type == MathProblemType.MAP) {
                    val loadedMap = mapData
                    if (loadedMap != null) {
                        val viewport = problem.mapViewportId?.let { MapViewport.find(it) } ?: MapViewport.WORLD
                        val mapAspect = remember(viewport) {
                            viewport.gridBounds().let { (it.width / it.height).toFloat().coerceIn(0.85f, 1.6f) }
                        }
                        val maxMapWidth = boundedAspectBoxMaxWidth(
                            viewportHeight = viewportHeight,
                            chromeReserve = if (window.isTabletLandscape) 210.dp else 260.dp,
                            aspect = mapAspect
                        )
                        CountryMapPicker(
                            mapData = loadedMap,
                            viewport = viewport,
                            targetIso2 = problem.correctAnswer,
                            wrongIso2 = wrongChoices,
                            solved = currentAttempt.isSolved,
                            hintRing = currentAttempt.hintsRevealed >= 2,
                            onCountryTapped = onChoiceSelected,
                            modifier = if (window.isTablet) {
                                Modifier.widthIn(max = maxMapWidth).align(Alignment.CenterHorizontally)
                            } else {
                                Modifier
                            }
                        )
                        CountryMapFeedback(
                            mapData = loadedMap,
                            targetIso2 = problem.correctAnswer,
                            lastWrongIso2 = wrongChoices.lastOrNull(),
                            solved = currentAttempt.isSolved
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    renderHintButton()
                } else if (problem.type == MathProblemType.FLAG) {
                    val flagGridModifier = if (window.isTablet) {
                        val flagChromeReserve = if (window.isTabletLandscape) 220.dp else 280.dp
                        val maxRowHeight = ((viewportHeight - flagChromeReserve) / 2f).coerceAtLeast(120.dp)
                        val maxCardWidth = (maxRowHeight - 24.dp) * (4f / 3f) + 20.dp
                        val flagGridMaxWidth = (maxCardWidth * 2f + 16.dp).coerceIn(320.dp, 720.dp)
                        Modifier
                            .widthIn(max = flagGridMaxWidth)
                            .fillMaxWidth()
                            .align(Alignment.CenterHorizontally)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    val flagGap = if (window.isTablet) 16.dp else 12.dp
                    Column(
                        modifier = flagGridModifier,
                        verticalArrangement = Arrangement.spacedBy(flagGap)
                    ) {
                        problem.choices.chunked(2).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(flagGap)
                            ) {
                                row.forEach { iso ->
                                    FlagChoiceCard(
                                        country = GeographyCountries.byIso(iso),
                                        isCorrect = correctnessOf(iso),
                                        onClick = { onChoiceSelected(iso) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    renderHintButton()
                } else if (useLandscapeClockSplit) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(0.42f)
                                .widthIn(max = 360.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(LixoColors.Surface)
                                .border(1.5.dp, LixoColors.Border, RoundedCornerShape(18.dp))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AnalogClockFace(
                                hour = problem.visualClockHour!!,
                                minute = problem.visualClockMinute!!,
                                modifier = Modifier.size(184.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(0.58f)) {
                            renderTextChoices()
                            Spacer(Modifier.height(12.dp))
                            renderHintButton()
                        }
                    }
                } else {
                    renderTextChoices()
                    Spacer(Modifier.height(12.dp))
                    renderHintButton()
                }
            }

            // End of Session Celebration
            completedResult?.let { (score, completion) ->
                val shownStars = CourseBonusCurriculum.starsForMathRun(
                    level.id,
                    score.starsEarned,
                    score.firstTryCorrectCount,
                    score.totalProblems
                )
                Spacer(Modifier.height(24.dp))
                LevelCompleteCard(
                    starsEarned = shownStars,
                    netNewStars = completion.netNewStarsAwarded,
                    statsSuffix = null,
                    showDuplicateGiftNote = completion.newlyUnlockedItems.isEmpty() &&
                        completion.giftOutcome?.isDuplicate == true,
                    showDuplicateChestNote = completion.chestOutcome?.isDuplicate == true,
                    onContinue = onCloseToMap,
                    continueEnabled = celebrationSequenceFinished,
                    modifier = Modifier
                        .then(if (window.isTablet) Modifier.widthIn(max = 600.dp) else Modifier)
                        .fillMaxWidth()
                        .align(Alignment.CenterHorizontally),
                    cornerContent = {
                        FlitChestMeter(
                            halfPoints = completion.updatedProfile.chestProgressHalfPoints,
                            thresholdHalf = content.dropRules.chestCostHalfPoints,
                            size = 44.dp,
                            animation = chestFillAnimation(
                                completion.updatedProfile.chestProgressHalfPoints,
                                completion.chestPointsAwardedHalf,
                                completion.chestOutcome != null,
                                content.dropRules.chestCostHalfPoints
                            ),
                            startDelayMillis = chestMeterStartDelayMillis(shownStars)
                        )
                    }
                ) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = LixoStrings.mathFirstTrySummary(score.firstTryCorrectCount, score.totalProblems),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = LixoColors.TextPrimary,
                        modifier = Modifier.testTag(MATH_FIRST_TRY_SUMMARY_TAG)
                    )
                    if (shownStars < 3 && score.firstTryCorrectCount < score.totalProblems) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = LixoStrings.MATH_ACCURACY_TIP,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LixoColors.TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (completion.chestOutcome?.newlyUnlockedItem != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = LixoStrings.CHEST_OPENED,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LixoColors.TextSecondary
                        )
                    }
                }
            }
        }

        // Duolingo-style Bottom Feedback Sheet (hidden until a choice has been checked)
        if (isSheetVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        when (lastCheckResult) {
                            true -> LixoColors.GreenTint
                            else -> LixoColors.GoldTint
                        }
                    )
                    .border(
                        1.dp,
                        when (lastCheckResult) {
                            true -> LixoColors.GreenLip
                            else -> LixoColors.GoldLip
                        }
                    )
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .align(Alignment.Center)
                ) {
                    if (lastCheckResult == true) {
                        val nextClick: () -> Unit = {
                            lastCheckResult = null
                            wrongChoices = emptySet()
                            if (currentIndex < attemptStates.size - 1) {
                                currentIndex++
                            }
                        }
                        if (window.isTabletLandscape) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = sheetBounce.value
                                        scaleY = sheetBounce.value
                                    }
                                ) {
                                    LixoIcon(icon = LixoIcons.Check, tint = LixoColors.GreenLip, size = 24.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Snyggt jobbat!",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LixoColors.GreenLip
                                    )
                                }
                                LixoButton(
                                    onClick = nextClick,
                                    variant = LixoButtonVariant.PRIMARY,
                                    modifier = Modifier.widthIn(min = 240.dp)
                                ) {
                                    Text(
                                        text = LixoStrings.MATH_NEXT_PROBLEM_BTN.uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = sheetBounce.value
                                    scaleY = sheetBounce.value
                                }
                            ) {
                                LixoIcon(icon = LixoIcons.Check, tint = LixoColors.GreenLip, size = 24.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Snyggt jobbat!",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LixoColors.GreenLip
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            LixoButton(
                                onClick = nextClick,
                                variant = LixoButtonVariant.PRIMARY,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = LixoStrings.MATH_NEXT_PROBLEM_BTN.uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LixoIcon(icon = LixoIcons.Bulb, tint = LixoColors.GoldLip, size = 24.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Inte riktigt — prova igen!",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = LixoColors.GoldLip
                            )
                        }
                    }
                }
            }
        }

        completedResult?.let { (score, completion) ->
            CelebrationSequenceHost(
                content = content,
                outcome = completion,
                starsEarned = CourseBonusCurriculum.starsForMathRun(
                    level.id,
                    score.starsEarned,
                    score.firstTryCorrectCount,
                    score.totalProblems
                ),
                onEquipItem = onEquipItem,
                onSelectAvatar = onSelectAvatar,
                onFinished = { celebrationSequenceFinished = true },
                ttsEngine = ttsEngine,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun AnalogClockFace(
    hour: Int,
    minute: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(color = Color.White, radius = radius, center = center)
        drawCircle(
            color = LixoColors.BorderDarker,
            radius = radius,
            center = center,
            style = Stroke(width = 6f)
        )

        for (h in 0 until 12) {
            val angleRad = ((h * 30.0 - 90.0) * PI / 180.0).toFloat()
            val inner = radius * 0.82f
            val outer = radius * 0.92f
            drawLine(
                color = LixoColors.TextSecondary,
                start = Offset(center.x + cos(angleRad) * inner, center.y + sin(angleRad) * inner),
                end = Offset(center.x + cos(angleRad) * outer, center.y + sin(angleRad) * outer),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }

        val hourAngleRad = (((hour % 12 + minute / 60f) * 30f - 90f) * (PI / 180.0)).toFloat()
        drawLine(
            color = LixoColors.Red,
            start = center,
            end = Offset(
                center.x + cos(hourAngleRad) * radius * 0.50f,
                center.y + sin(hourAngleRad) * radius * 0.50f
            ),
            strokeWidth = 8f,
            cap = StrokeCap.Round
        )

        val minAngleRad = ((minute * 6f - 90f) * (PI / 180.0)).toFloat()
        drawLine(
            color = LixoColors.Blue,
            start = center,
            end = Offset(
                center.x + cos(minAngleRad) * radius * 0.75f,
                center.y + sin(minAngleRad) * radius * 0.75f
            ),
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )

        drawCircle(color = LixoColors.TextPrimary, radius = 5f, center = center)
    }
}
