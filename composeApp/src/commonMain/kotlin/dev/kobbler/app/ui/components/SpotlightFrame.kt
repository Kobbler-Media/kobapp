package dev.kobbler.app.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor

/** Where a spotlight's picture sits on the page, and how it runs out into the page's colour. */
internal class SpotlightFrame(val size: DpSize, val fades: Density.(page: Color) -> List<Brush>)

/** [filled] takes a phone's whole screen, for a picture that comes in behind rows with no hero over it. */
internal fun spotlightFrame(formFactor: FormFactor, page: DpSize, filled: Boolean): SpotlightFrame = when (formFactor) {
    FormFactor.Phone -> if (filled) filledFrame(page) else phoneFrame(page)
    // The web page's numbers are for a screen half as far away again.
    FormFactor.TV -> wideFrame(page, 2f / 3f)
    FormFactor.Desktop -> wideFrame(page, 1f)
}

private fun phoneFrame(page: DpSize) = SpotlightFrame(DpSize(page.width, maxOf(340.dp, page.height * 0.46f))) { tint ->
    listOf(
        Brush.verticalGradient(0.45f to tint.copy(alpha = 0f), 1f to tint),
        Brush.verticalGradient(0.3f to tint.copy(alpha = 0f), 0.65f to tint.copy(alpha = 0.7f), 1f to tint),
    )
}

private fun filledFrame(page: DpSize) = SpotlightFrame(page) { tint ->
    listOf(Brush.verticalGradient(0.3f to tint.copy(alpha = 0f), 0.6f to tint.copy(alpha = 0.72f), 1f to tint.copy(alpha = 0.94f)))
}

private fun wideFrame(page: DpSize, scale: Float): SpotlightFrame {
    fun span(min: Int, share: Float, plus: Int, max: Int): Dp =
        (page.width * share + (plus * scale).dp).coerceIn((min * scale).dp, (max * scale).dp)

    val size = DpSize(maxOf(page.width * 0.72f, 900.dp * scale), span(520, 0.36f, 80, 940))
    val clearTo = span(280, 0.24f, 0, 520) / size.height
    val halfAt = span(410, 0.32f, 0, 720) / size.height
    return SpotlightFrame(size) { tint ->
        val clear = tint.copy(alpha = 0f)
        val left = (size.width - page.width).toPx()
        listOf(
            Brush.horizontalGradient(0f to tint, 0.38f to clear),
            Brush.horizontalGradient(listOf(tint.copy(alpha = 0.95f), clear), startX = left, endX = left + (page.width * 0.62f).toPx()),
            Brush.verticalGradient(0.45f to clear, 1f to tint),
            Brush.verticalGradient(clearTo to clear, halfAt to tint.copy(alpha = 0.55f), 1f to tint),
        )
    }
}
