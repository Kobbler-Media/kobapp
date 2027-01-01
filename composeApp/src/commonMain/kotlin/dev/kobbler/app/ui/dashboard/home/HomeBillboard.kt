package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.components.Spotlight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.WatchBar
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

const val HomeBillboardPlayTag = "home-billboard-play"
const val HomeBillboardDetailsTag = "home-billboard-details"
const val HomeBillboardProgressTag = "home-billboard-progress"

private val Legible = Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 2f), blurRadius = 12f)
private val ProgressWidth = 180.dp

// What the title and buttons need; the rest of the words come in as the hero has room for them.
private val EyebrowFrom = 210.dp
private val OverviewFrom = 270.dp

/** Standing on the page's backdrop, [height] tall: at the page's edge, or centred on a phone. */
@Composable
internal fun HomeBillboard(hero: HomeHero, height: Dp, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val phone = LocalFormFactor.current == FormFactor.Phone
    val about = hero.about
    Column(
        modifier,
        horizontalAlignment = if (phone) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(if (height < EyebrowFrom) 4.dp else 8.dp),
    ) {
        if (!phone && height >= EyebrowFrom) {
            Line(about.eyebrow.orEmpty(), KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), colors.action)
        }
        HeroTitle(about, phone, logoHeight = (height * 0.32f).coerceIn(44.dp, if (LocalFormFactor.current == FormFactor.TV) 72.dp else 96.dp))
        // Laid out even when empty, so stepping between items never shifts the block.
        Line(about.facts.orEmpty(), if (phone) KobappTheme.type.bodySm else KobappTheme.type.body, colors.textHi)
        // The block stands on its buttons, so a title without one moves only what is above.
        if (!phone && height >= OverviewFrom && !about.overview.isNullOrBlank()) {
            Text(
                about.overview,
                color = colors.textMd,
                style = KobappTheme.type.body.copy(shadow = Legible),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 640.dp),
            )
        }
        HeroActions(hero, phone, onFocused)
    }
}

@Composable
private fun HeroActions(hero: HomeHero, phone: Boolean, onFocused: () -> Unit) {
    val play = remember { FocusRequester() }
    Column(
        Modifier.padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Coming up from Up Next the nearest button is often Details; the row is always
        // entered on Play.
        Row(
            Modifier
                .focusKeyGroup("billboard")
                .focusProperties { onEnter = { play.requestFocus() } }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(if (phone) 10.dp else 12.dp),
        ) {
            KobButton(
                text = listOfNotNull(hero.lead.label, hero.remaining).joinToString(" · "),
                onClick = hero.lead.onClick,
                style = KobButtonStyle.Primary,
                size = KobButtonSize.Big,
                icon = hero.lead.icon,
                modifier = Modifier
                    .testTag(HomeBillboardPlayTag)
                    .focusKey("play", focusRequester = play, entryEligible = false)
                    .onFocusChanged { if (it.isFocused) onFocused() },
            )
            hero.details?.let { details ->
                KobButton(
                    text = details.label,
                    onClick = details.onClick,
                    size = KobButtonSize.Big,
                    modifier = Modifier
                        .testTag(HomeBillboardDetailsTag)
                        .focusKey("details", entryEligible = false)
                        .onFocusChanged { if (it.isFocused) onFocused() },
                )
            }
        }
        // Its room is kept when there is none, so stepping between items never shifts the block.
        Box(Modifier.width(ProgressWidth).height(4.dp)) {
            hero.progress?.let { WatchBar(it, Modifier.testTag(HomeBillboardProgressTag)) }
        }
    }
}

@Composable
private fun HeroTitle(about: Spotlight, phone: Boolean, logoHeight: Dp) {
    var failed by remember(about.logoUrl) { mutableStateOf(false) }
    if (about.logoUrl == null || failed) {
        Line(about.title.orEmpty(), KobappTheme.heroTitle, KobappTheme.colors.textHi)
        return
    }
    AsyncImage(
        model = about.logoUrl,
        contentDescription = about.title,
        contentScale = ContentScale.Fit,
        alignment = if (phone) Alignment.BottomCenter else Alignment.BottomStart,
        onError = { failed = true },
        modifier = Modifier.widthIn(max = if (LocalFormFactor.current == FormFactor.TV) 300.dp else 440.dp).fillMaxWidth(if (phone) 0.72f else 1f).heightIn(max = logoHeight),
    )
}

@Composable
private fun Line(text: String, style: TextStyle, color: Color) =
    Text(text, color = color, style = style.copy(shadow = Legible), maxLines = 1, overflow = TextOverflow.Ellipsis)
