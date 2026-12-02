package se.lixo.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import se.lixo.app.ui.theme.LixoColors

/**
 * Plan 078 follow-up ("Mythic golden chrome"): the locked visual design for `Rarity.MYTHIC`
 * item chrome — a saturated **golden background** plus a continuously rotating **vibrant,
 * multi-hue animated border** (magenta -> cyan -> lime -> gold -> magenta) — shared by every
 * surface that renders a mythic item (wardrobe card, reveal tile, unlock dialog via
 * [se.lixo.app.ui.components.celebration.ItemReveal.RarityItemTile]), so they all stay in sync.
 */
private val MythicSweepColors = listOf(
    Color(0xFFFF2D95), // magenta
    Color(0xFF00E5FF), // cyan
    Color(0xFFADFF2F), // lime
    Color(0xFFFFC800), // gold
    Color(0xFFFF2D95)  // back to magenta so the sweep wraps seamlessly
)

/**
 * Golden background fill used for the MYTHIC rarity's card/tile chrome, replacing the faint
 * rarity-tinted backgrounds every lower tier uses.
 */
val mythicGoldBackground: Brush
    get() = Brush.verticalGradient(listOf(LixoColors.Gold, LixoColors.GoldTint))

/**
 * Remembers the continuously looping 0..360 angle that drives every MYTHIC item's animated
 * border, so multiple mythic surfaces on screen stay visually in sync with each other.
 */
@Composable
fun rememberMythicBorderAngle(periodMillis: Int = 3200): Float {
    val angle by rememberInfiniteTransition(label = "mythicBorderRotation").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = periodMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mythicBorderAngle"
    )
    return angle
}

/**
 * Draws the MYTHIC rarity's continuously rotating vibrant sweep-gradient border around this
 * element's bounds (inset by half of [strokeWidth] so the full stroke stays visible). [angleDegrees]
 * should come from [rememberMythicBorderAngle] so every mythic surface rotates together.
 */
fun Modifier.mythicAnimatedBorder(
    angleDegrees: Float,
    cornerRadius: Dp,
    strokeWidth: Dp = 3.dp
): Modifier = drawWithContent {
    drawContent()
    val strokePx = strokeWidth.toPx()
    val inset = strokePx / 2f
    val cornerRadiusPx = (cornerRadius.toPx() - inset).coerceAtLeast(0f)
    rotate(angleDegrees) {
        drawRoundRect(
            brush = Brush.sweepGradient(MythicSweepColors),
            topLeft = Offset(inset, inset),
            size = Size(
                (size.width - strokePx).coerceAtLeast(0f),
                (size.height - strokePx).coerceAtLeast(0f)
            ),
            cornerRadius = CornerRadius(cornerRadiusPx),
            style = Stroke(width = strokePx)
        )
    }
}

/**
 * Card chrome for a MYTHIC-rarity item: saturated gold background + a continuously rotating
 * vibrant sweep-gradient border, standing in for [se.lixo.app.ui.theme.LixoCard]'s static
 * rarity-colored border/tint for this one top tier. Mirrors `LixoCard`'s rounded "3D lip"
 * structure so mythic cards stay the same size/shape as every other rarity's card in the same
 * grid, and the animated border stays visible even when the item is equipped (no static
 * override), so MYTHIC always reads as the top tier.
 */
@Composable
fun MythicItemChrome(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    strokeWidth: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val angle = rememberMythicBorderAngle()
    val shape = RoundedCornerShape(cornerRadius)
    val innerCornerRadius = (cornerRadius - 2.dp).coerceAtLeast(0.dp)
    val innerShape = RoundedCornerShape(innerCornerRadius)

    val baseModifier = modifier
        .clip(shape)
        .background(LixoColors.GoldLip)
        .padding(bottom = 3.dp)
        .clip(innerShape)
        .background(mythicGoldBackground)
        .mythicAnimatedBorder(angle, cornerRadius = innerCornerRadius, strokeWidth = strokeWidth)

    val finalModifier = if (onClick != null) {
        baseModifier.clickable { onClick() }
    } else {
        baseModifier
    }

    Box(
        modifier = finalModifier.padding(contentPadding),
        content = content
    )
}
