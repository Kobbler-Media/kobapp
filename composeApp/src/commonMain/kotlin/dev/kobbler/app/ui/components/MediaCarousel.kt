package dev.kobbler.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import dev.kobbler.app.theme.KobappTheme

@Composable
fun MediaCarousel(
    title: String,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
    // The page's own horizontal insets: the row bleeds through them to the screen edge, as
    // Home's rails run. A wide card's scale-up and ring overflow it by more than a
    // focus-ring bleed, and the row clips what overflows.
    bleedStart: Dp = pageGutter(),
    bleedEnd: Dp = bleedStart,
    topGap: Dp = KobappTheme.dimens.s2,
    titleGap: Dp = KobappTheme.dimens.s2,
    rowState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    val spacing = KobappTheme.dimens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topGap),
    ) {
        SectionHeading(
            title = title,
            seeAllLabel = if (onSeeAll != null) "see all →" else null,
            onSeeAll = onSeeAll,
        )
        Spacer(Modifier.height(titleGap))
        LazyRow(
            state = rowState,
            modifier = Modifier
                .bleedHorizontally(bleedStart, bleedEnd)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = bleedStart, end = bleedEnd),
            horizontalArrangement = Arrangement.spacedBy(spacing.s3),
            content = content,
        )
    }
}
