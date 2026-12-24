package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.ArtTint

private val NoArt = ArtTint(hue = 35, saturation = 8)
private const val MostSaturated = 38

/** How bright a surface tinted from artwork is; the hue and saturation are the art's own. */
internal object GuideLight {
    const val Later = 0.17f
    const val OnNow = 0.22f
    const val Watched = 0.31f
    const val Card = 0.26f
    const val Selected = 0.36f
    const val Stage = 0.17f
}

internal fun ArtTint?.surface(lightness: Float): Color {
    val tint = this ?: NoArt
    return Color.hsl(tint.hue.mod(360).toFloat(), tint.saturation.coerceIn(0, MostSaturated) / 100f, lightness)
}
