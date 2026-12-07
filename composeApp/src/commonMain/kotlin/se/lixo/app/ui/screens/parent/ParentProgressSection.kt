package se.lixo.app.ui.screens.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.parent.ParentProgressCalculator
import se.lixo.app.domain.parent.ParentProgressInsights
import se.lixo.app.domain.parent.PracticeCategory
import se.lixo.app.domain.parent.PracticeItem
import se.lixo.app.domain.parent.SubjectSummary
import se.lixo.app.ui.theme.LixoButton
import se.lixo.app.ui.theme.LixoButtonVariant
import se.lixo.app.ui.theme.LixoAdaptive
import se.lixo.app.ui.theme.LixoCard
import se.lixo.app.ui.theme.LixoCircleIconButton
import se.lixo.app.ui.theme.LixoColors
import se.lixo.app.ui.theme.LixoIcon
import se.lixo.app.ui.theme.LixoIcons
import se.lixo.app.ui.theme.LixoStrings
import kotlin.time.Instant

internal enum class ParentProgressTab { OVERVIEW, SUBJECTS, GROWTH }

private const val PRACTICE_PAGE_FIRST = 5
private const val PRACTICE_PAGE_MORE = 10
private const val MILESTONE_PAGE_FIRST = 8
private const val MILESTONE_PAGE_MORE = 10
private val progressCardPadding = PaddingValues(18.dp)

/**
 * Shared sibling profile switcher row used on both parent settings and the dedicated progress screen.
 */
@Composable
internal fun SiblingProfileSwitcher(
    profiles: List<ChildProfile>,
    activeProfile: ChildProfile,
    onSelectProfile: (ChildProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        profiles.forEach { child ->
            val isSelected = child.id == activeProfile.id
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) LixoColors.Green else LixoColors.Surface)
                    .then(
                        if (!isSelected) Modifier.border(1.dp, LixoColors.Border, RoundedCornerShape(12.dp))
                        else Modifier
                    )
                    .clickable { onSelectProfile(child) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = child.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                    color = if (isSelected) Color.White else LixoColors.TextPrimary
                )
            }
        }
    }
}

/**
 * Dedicated full-screen child progress dashboard (doc/plans/091), opened from Parent Settings.
 */
@Composable
internal fun ParentProgressScreen(
    profiles: List<ChildProfile>,
    activeProfile: ChildProfile,
    dailyActivity: Collection<DailyActivityRecord>,
    struggledWords: List<StruggledWordLog>,
    mistakes: List<MathErrorLog>,
    levels: List<CampaignLevel>,
    levelProgress: Map<String, LevelProgress>,
    today: LocalDate,
    onSelectProfile: (ChildProfile) -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LixoColors.Background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = LixoAdaptive.ParentMaxWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            LixoCircleIconButton(
                icon = LixoIcons.ArrowBack,
                onClick = onBack,
                modifier = Modifier.testTag("parent_progress_back")
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = LixoStrings.parentProgressScreenTitle(activeProfile.displayName),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = LixoColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        if (profiles.size > 1) {
            Spacer(Modifier.height(14.dp))
            SiblingProfileSwitcher(
                profiles = profiles,
                activeProfile = activeProfile,
                onSelectProfile = onSelectProfile
            )
        }

        Spacer(Modifier.height(14.dp))

        ParentProgressSection(
            profile = activeProfile,
            dailyActivity = dailyActivity,
            struggledWords = struggledWords,
            mistakes = mistakes,
            levels = levels,
            levelProgress = levelProgress,
            today = today
        )

        Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Child progress for the parent dashboard (doc/plans/087): Översikt | Ämnen | Utveckling.
 * Plain `Column`s only (no lazy lists): it lives inside the screen's vertical scroll.
 * Never renders the bare child name (the rename/delete tests count exact-match name nodes).
 */
@Composable
internal fun ParentProgressSection(
    profile: ChildProfile,
    dailyActivity: Collection<DailyActivityRecord>,
    struggledWords: List<StruggledWordLog>,
    mistakes: List<MathErrorLog>,
    levels: List<CampaignLevel>,
    levelProgress: Map<String, LevelProgress>,
    today: LocalDate,
    modifier: Modifier = Modifier
) {
    val timeZone = TimeZone.currentSystemDefault()
    val insights = remember(profile, dailyActivity, struggledWords, mistakes, levels, levelProgress, today) {
        ParentProgressCalculator.build(
            profile = profile,
            dailyActivity = dailyActivity,
            struggledWords = struggledWords,
            mistakes = mistakes,
            levels = levels,
            levelProgress = levelProgress,
            today = today,
            timeZone = timeZone
        )
    }
    var tab by remember(profile.id) { mutableStateOf(ParentProgressTab.OVERVIEW) }
    var subject by remember(profile.id) { mutableStateOf(Subject.SWEDISH) }

    Column(modifier = modifier.fillMaxWidth()) {
        ProgressTabRow(selected = tab, onSelect = { tab = it })
        Spacer(Modifier.height(14.dp))
        when (tab) {
            ParentProgressTab.OVERVIEW -> ProgressOverview(
                profile = profile,
                insights = insights,
                onOpenSubject = { subject = it; tab = ParentProgressTab.SUBJECTS },
                onSeeGrowth = { tab = ParentProgressTab.GROWTH }
            )
            ParentProgressTab.SUBJECTS -> ProgressSubjects(
                profile = profile,
                insights = insights,
                subject = subject,
                today = today,
                timeZone = timeZone,
                onSelectSubject = { subject = it }
            )
            ParentProgressTab.GROWTH -> ProgressGrowth(
                profile = profile,
                insights = insights,
                today = today
            )
        }
    }
}

// ---------------------------------------------------------------- tabs

@Composable
private fun ProgressTabRow(selected: ParentProgressTab, onSelect: (ParentProgressTab) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            Triple(ParentProgressTab.OVERVIEW, LixoStrings.PARENT_TAB_OVERVIEW, "parent_progress_tab_overview"),
            Triple(ParentProgressTab.SUBJECTS, LixoStrings.PARENT_TAB_SUBJECTS, "parent_progress_tab_subjects"),
            Triple(ParentProgressTab.GROWTH, LixoStrings.PARENT_TAB_GROWTH, "parent_progress_tab_growth")
        ).forEach { (tab, label, tag) ->
            Pill(
                text = label,
                selected = tab == selected,
                onClick = { onSelect(tab) },
                modifier = Modifier.weight(1f).testTag(tag)
            )
        }
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) LixoColors.Green else LixoColors.Surface)
            .then(
                if (!selected) Modifier.border(1.dp, LixoColors.Border, RoundedCornerShape(12.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
            color = if (selected) Color.White else LixoColors.TextPrimary,
            textAlign = TextAlign.Center
        )
    }
}

// ---------------------------------------------------------------- overview

private fun subjectIcon(subject: Subject): Pair<ImageVector, Color> = when (subject) {
    Subject.SWEDISH -> LixoIcons.Book to LixoColors.Blue
    Subject.MATH -> LixoIcons.Calculator to LixoColors.GreenLip
    Subject.ENGLISH -> LixoIcons.Bulb to LixoColors.Orange
    Subject.GEOGRAPHY -> LixoIcons.Globe to LixoColors.Blue
}

@Composable
private fun ProgressTile(
    icon: ImageVector,
    tint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    LixoCard(modifier = modifier, cornerRadius = 16.dp, contentPadding = PaddingValues(16.dp)) {
        Column {
            LixoIcon(icon = icon, tint = tint, size = 22.dp)
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = LixoColors.TextPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LixoColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ProgressOverview(
    profile: ChildProfile,
    insights: ParentProgressInsights,
    onOpenSubject: (Subject) -> Unit,
    onSeeGrowth: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProgressTile(
                icon = LixoIcons.Flame,
                tint = LixoColors.Orange,
                value = LixoStrings.parentStreakValue(profile.currentStreakDays),
                label = LixoStrings.parentBestStreak(profile.bestStreakDays),
                modifier = Modifier.weight(1f)
            )
            ProgressTile(
                icon = LixoIcons.Star,
                tint = LixoColors.GoldLip,
                value = "${profile.totalStars}",
                label = LixoStrings.PARENT_TILE_STARS,
                modifier = Modifier.weight(1f)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProgressTile(
                icon = LixoIcons.Check,
                tint = LixoColors.Green,
                value = "${insights.totalActiveDays}",
                label = LixoStrings.PARENT_TILE_ACTIVE_DAYS,
                modifier = Modifier.weight(1f)
            )
            ProgressTile(
                icon = LixoIcons.Trophy,
                tint = LixoColors.Gold,
                value = "${insights.totalLevelsCleared}",
                label = LixoStrings.PARENT_TILE_LEVELS,
                modifier = Modifier.weight(1f)
            )
        }

        LixoCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 18.dp,
            contentPadding = progressCardPadding
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                insights.subjects.forEach { summary ->
                    SubjectRow(summary = summary, onClick = { onOpenSubject(summary.subject) })
                }
            }
        }

        LixoButton(
            onClick = onSeeGrowth,
            variant = LixoButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth().testTag("parent_see_growth")
        ) {
            Text(LixoStrings.PARENT_SEE_GROWTH_BTN, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SubjectRow(summary: SubjectSummary, onClick: () -> Unit) {
    val (icon, tint) = subjectIcon(summary.subject)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("parent_subject_row_${summary.subject.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LixoIcon(icon = icon, tint = tint, size = 26.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = LixoStrings.subjectName(summary.subject),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LixoColors.TextPrimary
            )
            Text(
                text = LixoStrings.parentSubjectSummaryLine(summary),
                style = MaterialTheme.typography.labelMedium,
                color = LixoColors.TextSecondary
            )
            Text(
                text = LixoStrings.parentLevelsProgress(summary.levelsCleared, summary.levelsTotal),
                style = MaterialTheme.typography.labelSmall,
                color = LixoColors.TextMuted
            )
        }
        if (summary.openPractice.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(LixoColors.OrangeTint)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = LixoStrings.parentOpenPracticeBadge(summary.openPractice.size),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = LixoColors.OrangeLip
                )
            }
        }
    }
}

// ---------------------------------------------------------------- subjects

@Composable
private fun ProgressSubjects(
    profile: ChildProfile,
    insights: ParentProgressInsights,
    subject: Subject,
    today: LocalDate,
    timeZone: TimeZone,
    onSelectSubject: (Subject) -> Unit
) {
    val summary = insights.subjects.first { it.subject == subject }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            insights.subjects.forEach { s ->
                Pill(
                    text = LixoStrings.subjectName(s.subject),
                    selected = s.subject == subject,
                    onClick = { onSelectSubject(s.subject) },
                    modifier = Modifier.weight(1f).testTag("parent_subject_chip_${s.subject.id}")
                )
            }
        }
        SubjectStatsCard(summary)
        PracticeCard(
            profileId = profile.id,
            summary = summary,
            today = today,
            timeZone = timeZone
        )
    }
}

@Composable
private fun SubjectStatsCard(summary: SubjectSummary) {
    val stats = buildList {
        add("${summary.levelsCleared}/${summary.levelsTotal}" to LixoStrings.PARENT_TILE_LEVELS)
        add("${summary.threeStarLevels}" to LixoStrings.PARENT_STAT_THREE_STAR_LEVELS)
        add("${summary.starsEarned}" to LixoStrings.PARENT_STAT_STARS)
        when (summary.subject) {
            Subject.SWEDISH -> {
                add("${summary.readingMinutes}" to LixoStrings.PARENT_STAT_READING_MINUTES)
                if (summary.wordsRead > 0) add("${summary.wordsRead}" to LixoStrings.PARENT_STAT_WORDS_READ)
                if (summary.bestWpm > 0) add(LixoStrings.parentWpmValue(summary.bestWpm) to LixoStrings.PARENT_STAT_BEST_WPM)
            }
            Subject.MATH -> add("${summary.mathProblems}" to LixoStrings.PARENT_STAT_MATH_PROBLEMS)
            Subject.ENGLISH, Subject.GEOGRAPHY -> add("${summary.tasksCompleted}" to LixoStrings.PARENT_STAT_TASKS)
        }
    }
    LixoCard(
        modifier = Modifier.fillMaxWidth().testTag("parent_subject_stats"),
        cornerRadius = 18.dp,
        contentPadding = progressCardPadding
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            stats.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (value, label) ->
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = value,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = LixoColors.TextPrimary
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = LixoColors.TextSecondary
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Filter key: one chip per category, math split by problem type. */
private data class PracticeFilter(val category: PracticeCategory, val mathTypeId: String?)

private fun PracticeItem.filterKey(): PracticeFilter =
    PracticeFilter(category, if (category == PracticeCategory.MATH_TYPE) mathType?.id else null)

private fun PracticeFilter.label(items: List<PracticeItem>): String {
    val mathType = items.firstOrNull { it.filterKey() == this }?.mathType
    return LixoStrings.practiceCategoryName(category, mathType)
}

private fun PracticeFilter.tag(): String = "parent_practice_filter_${mathTypeId ?: category.name.lowercase()}"

@Composable
private fun PracticeCard(
    profileId: String,
    summary: SubjectSummary,
    today: LocalDate,
    timeZone: TimeZone
) {
    val open = summary.openPractice
    val filters = remember(open) { open.map { it.filterKey() }.distinct() }
    var filter by remember(profileId, summary.subject) { mutableStateOf<PracticeFilter?>(null) }
    // The selected category can disappear (e.g. all of it was mastered meanwhile).
    val activeFilter = filter?.takeIf { it in filters }
    val filtered = if (activeFilter == null) open else open.filter { it.filterKey() == activeFilter }
    var visible by remember(profileId, summary.subject, activeFilter) { mutableIntStateOf(PRACTICE_PAGE_FIRST) }
    var showMastered by remember(profileId, summary.subject) { mutableStateOf(false) }
    var masteredVisible by remember(profileId, summary.subject) { mutableIntStateOf(PRACTICE_PAGE_FIRST) }
    val showFilters = filters.size >= 2

    LixoCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        contentPadding = progressCardPadding
    ) {
        Column {
            Text(
                text = LixoStrings.PARENT_PRACTICE_TITLE,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LixoColors.TextPrimary
            )
            Text(
                text = LixoStrings.PARENT_PRACTICE_LOCAL_NOTE,
                style = MaterialTheme.typography.labelSmall,
                color = LixoColors.TextSecondary
            )
            Spacer(Modifier.height(10.dp))

            if (showFilters) {
                FilterChips(
                    filters = filters,
                    items = open,
                    selected = activeFilter,
                    onSelect = { filter = it }
                )
                Spacer(Modifier.height(10.dp))
            }

            if (filtered.isEmpty()) {
                Text(
                    text = LixoStrings.PARENT_PRACTICE_EMPTY,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LixoColors.TextSecondary
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().testTag("parent_practice_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    filtered.take(visible).forEach { item ->
                        PracticeRow(item = item, showCategory = !showFilters)
                    }
                }
                val remaining = filtered.size - visible
                if (remaining > 0) {
                    Spacer(Modifier.height(8.dp))
                    LixoButton(
                        onClick = { visible += PRACTICE_PAGE_MORE },
                        variant = LixoButtonVariant.GHOST,
                        modifier = Modifier.fillMaxWidth().testTag("parent_practice_show_more")
                    ) {
                        Text(LixoStrings.parentShowMore(remaining), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            val mastered = summary.masteredPractice
            if (mastered.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LixoButton(
                    onClick = { showMastered = !showMastered },
                    variant = LixoButtonVariant.GHOST,
                    modifier = Modifier.fillMaxWidth().testTag("parent_mastered_toggle")
                ) {
                    Text(
                        text = if (showMastered) LixoStrings.PARENT_HIDE_MASTERED
                        else LixoStrings.parentShowMastered(mastered.size),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (showMastered) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth().testTag("parent_mastered_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        mastered.take(masteredVisible).forEach { item ->
                            MasteredRow(item = item, today = today, timeZone = timeZone)
                        }
                    }
                    val masteredRemaining = mastered.size - masteredVisible
                    if (masteredRemaining > 0) {
                        Spacer(Modifier.height(8.dp))
                        LixoButton(
                            onClick = { masteredVisible += PRACTICE_PAGE_MORE },
                            variant = LixoButtonVariant.GHOST,
                            modifier = Modifier.fillMaxWidth().testTag("parent_mastered_show_more")
                        ) {
                            Text(LixoStrings.parentShowMore(masteredRemaining), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChips(
    filters: List<PracticeFilter>,
    items: List<PracticeItem>,
    selected: PracticeFilter?,
    onSelect: (PracticeFilter?) -> Unit
) {
    // Wrap onto several rows instead of a horizontal scroller: the dashboard scrolls vertically.
    val entries = listOf<PracticeFilter?>(null) + filters
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        entries.chunked(3).forEach { rowEntries ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowEntries.forEach { entry ->
                    Pill(
                        text = entry?.label(items) ?: LixoStrings.PARENT_FILTER_ALL,
                        selected = entry == selected,
                        onClick = { onSelect(entry) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag(entry?.tag() ?: "parent_practice_filter_all")
                    )
                }
                repeat(3 - rowEntries.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PracticeRow(item: PracticeItem, showCategory: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = LixoColors.TextPrimary
            )
            item.detail?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = LixoColors.TextSecondary
                )
            }
            if (showCategory) {
                Text(
                    text = LixoStrings.practiceCategoryName(item.category, item.mathType),
                    style = MaterialTheme.typography.labelSmall,
                    color = LixoColors.Blue
                )
            }
        }
        Text(
            text = if (item.category == PracticeCategory.READING_WORD) {
                LixoStrings.parentWordStruggled(item.occurrences)
            } else {
                LixoStrings.parentMistakeDetail(item.wrongAttempts, item.hintsUsed)
            },
            style = MaterialTheme.typography.labelMedium,
            color = LixoColors.TextSecondary
        )
    }
}

@Composable
private fun MasteredRow(item: PracticeItem, today: LocalDate, timeZone: TimeZone) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LixoIcon(icon = LixoIcons.Check, tint = LixoColors.Green, size = 18.dp, modifier = Modifier.padding(top = 2.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = LixoColors.TextPrimary
            )
            item.masteredAtEpochMillis?.let { millis ->
                val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).date
                Text(
                    text = LixoStrings.parentMasteredSince(LixoStrings.shortDateSv(date, today.year)),
                    style = MaterialTheme.typography.labelMedium,
                    color = LixoColors.TextSecondary
                )
            }
        }
    }
}

// ---------------------------------------------------------------- growth

@Composable
private fun ProgressGrowth(profile: ChildProfile, insights: ParentProgressInsights, today: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GrowthCard(profile, insights)
        WeeksCard(insights, today)
        MilestonesCard(insights, today)
    }
}

@Composable
private fun GrowthCard(profile: ChildProfile, insights: ParentProgressInsights) {
    val g = insights.growth
    val lines = buildList {
        val first = g.firstWpm
        val recent = g.recentWpm
        if (first != null && recent != null && first != recent) add(LixoStrings.parentWpmGrowth(first, recent))
        if (g.totalWordsRead > 0) add(LixoStrings.parentWordsRead(g.totalWordsRead))
        if (g.wordsMastered > 0 || g.problemsMastered > 0) {
            add(LixoStrings.parentMasteredGrowth(g.wordsMastered, g.problemsMastered))
        }
        if (g.levelsCleared > 0) add(LixoStrings.parentLevelsClearedLine(g.levelsCleared))
        if (g.activeDays > 0) add(LixoStrings.parentActiveDaysLine(g.activeDays))
    }
    LixoCard(
        modifier = Modifier.fillMaxWidth().testTag("parent_growth_card"),
        cornerRadius = 18.dp,
        contentPadding = progressCardPadding
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = LixoStrings.parentGrowthTitle(profile.displayName),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LixoColors.TextPrimary
            )
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LixoColors.TextPrimary
                )
            }
        }
    }
}

private val weekBarMaxHeight: Dp = 80.dp
private val weekBarMinHeight: Dp = 4.dp

@Composable
private fun WeeksCard(insights: ParentProgressInsights, today: LocalDate) {
    LixoCard(
        modifier = Modifier.fillMaxWidth().testTag("parent_timeline_weeks"),
        cornerRadius = 18.dp,
        contentPadding = progressCardPadding
    ) {
        Column {
            Text(
                text = LixoStrings.PARENT_WEEKS_TITLE,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LixoColors.TextPrimary
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                insights.weeks.forEachIndexed { index, week ->
                    val label = LixoStrings.shortDateSv(week.weekStart, today.year)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier.height(weekBarMaxHeight).fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            val barHeight = (weekBarMaxHeight * (week.activeDays / 7f)).coerceAtLeast(weekBarMinHeight)
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (week.activeDays > 0) LixoColors.Green else LixoColors.Border)
                                    .semantics { contentDescription = LixoStrings.parentWeekBarA11y(label, week.activeDays) }
                                    .testTag("parent_week_bar_$index")
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = LixoColors.TextMuted,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
            }
            insights.weeks.lastOrNull()?.let { last ->
                Spacer(Modifier.height(10.dp))
                Text(
                    text = LixoStrings.parentThisWeek(last.activeDays, last.tasks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LixoColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun MilestonesCard(insights: ParentProgressInsights, today: LocalDate) {
    var visible by remember { mutableIntStateOf(MILESTONE_PAGE_FIRST) }
    val milestones = insights.milestones
    LixoCard(
        modifier = Modifier.fillMaxWidth().testTag("parent_milestone_list"),
        cornerRadius = 18.dp,
        contentPadding = progressCardPadding
    ) {
        Column {
            Text(
                text = LixoStrings.PARENT_MILESTONES_TITLE,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LixoColors.TextPrimary
            )
            Spacer(Modifier.height(10.dp))
            if (milestones.isEmpty()) {
                Text(
                    text = LixoStrings.PARENT_MILESTONES_EMPTY,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LixoColors.TextSecondary
                )
            } else {
                val shown = milestones.take(visible)
                shown.forEachIndexed { index, milestone ->
                    val isLast = index == shown.lastIndex
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Column(
                            modifier = Modifier.width(16.dp).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 5.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(LixoColors.Green)
                            )
                            if (!isLast) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .weight(1f)
                                        .background(LixoColors.Border)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 12.dp)) {
                            Text(
                                text = LixoStrings.milestoneText(milestone.kind, milestone.value),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = LixoColors.TextPrimary
                            )
                            Text(
                                text = LixoStrings.shortDateSv(milestone.date, today.year),
                                style = MaterialTheme.typography.labelMedium,
                                color = LixoColors.TextMuted
                            )
                        }
                    }
                }
                val remaining = milestones.size - visible
                if (remaining > 0) {
                    Spacer(Modifier.height(8.dp))
                    LixoButton(
                        onClick = { visible += MILESTONE_PAGE_MORE },
                        variant = LixoButtonVariant.GHOST,
                        modifier = Modifier.fillMaxWidth().testTag("parent_milestones_show_more")
                    ) {
                        Text(LixoStrings.parentShowMore(remaining), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
