package dev.kobbler.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.focusKey

/** Hiding less than this saves no more room than saying so takes. */
private const val WorthHiding = 3

@Composable
fun ExpandableText(
    text: String,
    modifier: Modifier = Modifier,
    collapsedMaxLines: Int = 4,
) {
    val colors = KobappTheme.colors
    val style = KobappTheme.type.body
    val measurer = rememberTextMeasurer()
    var expanded by remember(text) { mutableStateOf(false) }

    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val folds = remember(text, style, width, measurer) {
            measurer.measure(text, style, constraints = Constraints(maxWidth = width)).lineCount >= collapsedMaxLines + WorthHiding
        }
        Column(Modifier.animateContentSize()) {
            Text(
                text,
                style = style,
                color = colors.textHi.copy(alpha = 0.85f),
                maxLines = if (folds && !expanded) collapsedMaxLines else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
            if (folds) {
                Spacer(Modifier.height(4.dp))
                Text(
                    if (expanded) "Show less" else "Show more",
                    style = KobappTheme.type.caption,
                    color = colors.action,
                    modifier = Modifier
                        .focusKey("synopsis.more", entryEligible = false)
                        .tvAutoGlow(cornerRadiusDp = 6f, scale = TvFocusScale.Subtle)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { expanded = !expanded },
                )
            }
        }
    }
}
