package dev.kobbler.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.util.lerp
import dev.kobbler.app.platform.dither

/** Channel by channel, as CSS mixes: Compose's own lerp goes by way of Oklab and lands on another colour. */
internal fun mixRgb(from: Color, to: Color, amount: Float) = Color(
    red = lerp(from.red, to.red, amount),
    green = lerp(from.green, to.green, amount),
    blue = lerp(from.blue, to.blue, amount),
)

/** [brush] over [area] without the bands a long fade between near colours shows in 8 bits. */
internal fun DrawScope.fade(brush: Brush, area: Rect = Rect(Offset.Zero, size)) = drawIntoCanvas { canvas ->
    val paint = Paint().apply { dither() }
    brush.applyTo(size, paint, 1f)
    canvas.drawRect(area, paint)
}
