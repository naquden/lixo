package se.lixo.app.ui.components.reading

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

private val PauseMarkStyle = SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.Black)

private fun storyWordAnnotated(text: String): AnnotatedString = buildAnnotatedString {
    storyWordSegments(text).forEach { (run, isPauseMark) ->
        if (isPauseMark) withStyle(PauseMarkStyle) { append(run) } else append(run)
    }
}

/**
 * One story word. Its size never depends on [isEmphasized]: an invisible ExtraBold copy of the text
 * reserves the width, so the word chip keeps the same bounds in every state and the surrounding
 * `FlowRow` never re-wraps while the highlight moves. "." and "," are drawn larger from the first frame.
 */
@Composable
fun StoryWordText(
    text: String,
    isEmphasized: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val annotated = storyWordAnnotated(text)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = annotated,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.alpha(0f).clearAndSetSemantics {}
        )
        Text(
            text = annotated,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = if (isEmphasized) FontWeight.ExtraBold else FontWeight.Medium,
            color = color
        )
    }
}
