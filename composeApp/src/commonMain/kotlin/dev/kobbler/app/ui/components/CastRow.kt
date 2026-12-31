package dev.kobbler.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.CastMember
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.detail.LocalTitleLinks
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

private const val MAX_CAST = 20

@Composable
fun CastRow(
    cast: List<CastMember>,
    modifier: Modifier = Modifier,
    gutter: Dp = 0.dp,
) {
    if (cast.isEmpty()) return
    val links = LocalTitleLinks.current
    val items = cast.take(MAX_CAST)
    val scrollState = rememberLazyListState()
    // The row spans the page, so a search down into it from a full-width episode row
    // resolves geometrically and lands on whichever card sits nearest the middle. Enter
    // as a group instead and the first name always wins.
    val entry = remember { FocusRequester() }
    Column(
        modifier
            .focusKeyGroup("cast")
            // Guarded: the row is lazy, so after scrolling it the first card can be out
            // of composition when focus comes back, and requesting an unattached
            // requester throws — which would drop the enter entirely.
            .focusProperties { onEnter = { runCatching { entry.requestFocus() } } }
            .focusGroup(),
    ) {
        SectionHeading(title = "Cast", accent = null)
        Spacer(Modifier.height(12.dp))
        val bleed = maxOf(gutter, rowEdgeBleed())
        FocusEdgeSlack {
            LazyRow(
                state = scrollState,
                modifier = Modifier.bleedHorizontally(bleed).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(horizontal = bleed),
            ) {
                items(items.size) { index ->
                    CastCard(
                        member = items[index],
                        onClick = links?.person(items[index]),
                        modifier = Modifier
                            .focusKey("member.$index")
                            .then(if (index == 0) Modifier.focusRequester(entry) else Modifier),
                    )
                }
            }
        }
    }
}

@Composable
private fun CastCard(member: CastMember, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val focusState = rememberTvFocusState()
    Column(
        modifier
            .width(if (LocalFormFactor.current == FormFactor.Phone) 104.dp else 132.dp)
            .onFocusChanged { focusState.isFocused = it.isFocused }
            .then(if (onClick != null) Modifier.clickable(interactionSource = null, indication = null, onClick = onClick) else Modifier.focusable()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .tvFocusGlow(focusState, cornerRadiusDp = 10f, scale = TvFocusScale.Standard)
                .clip(KobappTheme.shapes.poster)
                .background(colors.elev2),
            contentAlignment = Alignment.Center,
        ) {
            if (member.imageUrl != null) {
                AsyncImage(
                    model = member.imageUrl,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -0.6f),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Outlined.Person, contentDescription = member.name, tint = colors.textLo, modifier = Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            member.name,
            style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textHi,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.tvMarquee(focusState.isFocused),
        )
        if (member.character != null) {
            Text(
                member.character,
                style = KobappTheme.type.caption,
                color = colors.textLo,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.tvMarquee(focusState.isFocused),
            )
        }
    }
}
