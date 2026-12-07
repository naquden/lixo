package se.lixo.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Window width classification derived from the container's measured `(maxWidth, maxHeight)`
 * (typically from `BoxWithConstraints`), so iPad Split View, Android multi-window, and forced-size
 * UI tests all classify by their actual available bounds.
 */
enum class LixoWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

data class LixoWindowLayout(
    val widthDp: Dp,
    val heightDp: Dp,
    val widthClass: LixoWidthClass,
) {
    val isTablet: Boolean get() = widthClass != LixoWidthClass.COMPACT
    val isExpanded: Boolean get() = widthClass == LixoWidthClass.EXPANDED
    val isLandscape: Boolean get() = widthDp > heightDp
    val isTabletLandscape: Boolean get() = isTablet && isLandscape
    val screenHorizontalPadding: Dp get() = if (isTablet) 28.dp else 20.dp
}

fun classifyLixoWindow(widthDp: Dp, heightDp: Dp): LixoWindowLayout {
    val widthClass = when {
        widthDp < 600.dp -> LixoWidthClass.COMPACT
        widthDp < 840.dp -> LixoWidthClass.MEDIUM
        else -> LixoWidthClass.EXPANDED
    }
    return LixoWindowLayout(widthDp = widthDp, heightDp = heightDp, widthClass = widthClass)
}

/**
 * Shared max-width tokens for tablet portrait and landscape layouts.
 */
object LixoAdaptive {
    val DialogMaxWidth = 480.dp
    val FormMaxWidth = 560.dp
    val SheetMaxWidth = 600.dp
    val NavBarMaxWidth = 640.dp
    val ReadingMaxWidth = 720.dp
    val ParentMaxWidth = 760.dp
    val QuizPortraitMaxWidth = 760.dp
    val QuizLandscapeMaxWidth = 920.dp
    val MapChromeMaxWidth = 760.dp
    val MapPathMaxWidth = 520.dp
    val VillageMaxWidth = 860.dp
    val VillagePlotsMaxWidth = 620.dp
    val TrophiesMaxWidth = 960.dp
    val WardrobePortraitMaxWidth = 960.dp
    val WardrobeLandscapeMaxWidth = 1200.dp
}

/**
 * Computes the column count for the tablet vertical wardrobe grid so unlocked items fill the
 * available pane width cleanly instead of huddling on the left.
 */
fun wardrobeTabletColumns(
    availableWidthDp: Float,
    minCardWidthDp: Float = 136f,
    gapDp: Float = 12f
): Int = ((availableWidthDp + gapDp) / (minCardWidthDp + gapDp)).toInt().coerceIn(3, 7)

/**
 * Computes the maximum width of an aspect-ratio box (such as `CountryMapPicker`) so its resulting
 * height (`width / aspect`) stays within `viewportHeight - chromeReserve`.
 */
fun boundedAspectBoxMaxWidth(
    viewportHeight: Dp,
    chromeReserve: Dp,
    aspect: Float,
    minHeight: Dp = 240.dp
): Dp = (viewportHeight - chromeReserve).coerceAtLeast(minHeight) * aspect
