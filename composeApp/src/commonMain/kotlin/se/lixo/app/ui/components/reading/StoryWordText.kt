package se.lixo.app.ui.components.reading

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val PauseMarkStyle = SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.Black)

private fun storyWordAnnotated(text: String): AnnotatedString = buildAnnotatedString {
    storyWordSegments(text).forEach { (run, isPauseMark) ->
        if (isPauseMark) withStyle(PauseMarkStyle) { append(run) } else append(run)
    }
}

/**
 * Reports [lineHeightPx] as the height and places the text so its first baseline sits at [baselinePx].
 * A larger span grows the measured line (fixed `lineHeight` does not cap it), so without this an
 * enlarged pause mark would make its chip taller and lift the letters off the neighbours' baseline.
 */
private fun Modifier.onLetterLine(lineHeightPx: Int, baselinePx: Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val ownBaseline = placeable[FirstBaseline]
    val dy = if (ownBaseline == AlignmentLine.Unspecified) 0 else baselinePx - ownBaseline
    layout(placeable.width, lineHeightPx) { placeable.place(0, dy) }
}

/**
 * One story word. Its size never depends on [isEmphasized]: an invisible ExtraBold copy of the text
 * reserves the width, so the word chip keeps the same bounds in every state and the surrounding
 * `FlowRow` never re-wraps while the highlight moves. "." and "," are drawn larger from the first frame,
 * but the height and baseline always come from the plain-size letters.
 */
@Composable
fun StoryWordText(
    text: String,
    isEmphasized: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val style = MaterialTheme.typography.titleLarge
    val annotated = remember(text) { storyWordAnnotated(text) }
    val measurer = rememberTextMeasurer()
    val letterLine = remember(text, style, measurer) {
        measurer.measure(text, style.copy(fontWeight = FontWeight.ExtraBold), softWrap = false, maxLines = 1)
    }
    val lineModifier = Modifier.onLetterLine(letterLine.size.height, letterLine.firstBaseline.roundToInt())
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = annotated,
            style = style,
            fontWeight = FontWeight.ExtraBold,
            modifier = lineModifier.alpha(0f).clearAndSetSemantics {}
        )
        Text(
            text = annotated,
            style = style,
            fontWeight = if (isEmphasized) FontWeight.ExtraBold else FontWeight.Medium,
            color = color,
            modifier = lineModifier
        )
    }
}
