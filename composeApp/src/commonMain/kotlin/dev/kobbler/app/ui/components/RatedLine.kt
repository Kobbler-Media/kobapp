package dev.kobbler.app.ui.components

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import dev.kobbler.app.theme.KobappColors
import dev.kobbler.app.theme.ratingColor
import kotlin.math.roundToInt

private const val ScoreOutOf = 10
private const val ScoreTint = 0.7f

/** [facts] with a community score after them, tinted by how good it is. TMDB gives 0 to a title nobody has rated. */
internal fun ratedLine(facts: String, score: Float?, colors: KobappColors): AnnotatedString = buildAnnotatedString {
    append(facts)
    if (score == null || score <= 0f) return@buildAnnotatedString
    if (facts.isNotEmpty()) append(" · ")
    withStyle(SpanStyle(color = lerp(colors.textLo, ratingColor(score, ScoreOutOf, colors), ScoreTint))) {
        append("${(score * 10).roundToInt() / 10.0}")
    }
}
