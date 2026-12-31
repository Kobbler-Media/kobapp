package dev.kobbler.app.ui.dashboard.home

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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.detail.PrimaryAction
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

const val HomeBillboardPlayTag = "home-billboard-play"
const val HomeBillboardDetailsTag = "home-billboard-details"
const val HomeBillboardProgressTag = "home-billboard-progress"

private val Legible = Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 2f), blurRadius = 12f)
private val ButtonRadius = 24.dp
private val ButtonWidth = 180.dp
private val PhoneButtonWidth = 150.dp

// What the title and buttons need; the rest of the words come in as the hero has room for them.
private val EyebrowFrom = 210.dp
private val OverviewFrom = 270.dp

/** Standing on the page's backdrop, [height] tall: at the page's edge, or centred on a phone. */
@Composable
internal fun HomeBillboard(hero: HomeHero, height: Dp, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val colors = KobappTheme.colors
    val phone = LocalFormFactor.current == FormFactor.Phone
    val buttonWidth = if (phone) PhoneButtonWidth else ButtonWidth
    val about = hero.about
    Column(
        modifier,
        horizontalAlignment = if (phone) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(if (height < EyebrowFrom) 4.dp else 8.dp),
    ) {
        if (!phone && height >= EyebrowFrom) {
            Line(about.eyebrow.orEmpty(), KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), colors.action)
        }
        HeroTitle(about, phone, logoHeight = (height * 0.32f).coerceIn(44.dp, 96.dp))
        // Laid out even when empty, and both buttons are a fixed width whatever their label,
        // so stepping between items never shifts the block.
        Line(about.facts.orEmpty(), if (phone) KobappTheme.type.bodySm else KobappTheme.type.body, colors.textHi)
        if (!phone && height >= OverviewFrom) {
            Text(
                about.overview.orEmpty(),
                color = colors.textMd,
                style = KobappTheme.type.body.copy(shadow = Legible),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 640.dp),
            )
        }
        val play = remember { FocusRequester() }
        // Coming up from Up Next the nearest button is often Details; the row is always
        // entered on Play.
        Row(
            Modifier
                .padding(top = 4.dp)
                .focusKeyGroup("billboard")
                .focusProperties { onEnter = { play.requestFocus() } }
                .focusGroup()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PrimaryAction(
                icon = hero.lead.icon,
                label = hero.lead.label,
                onClick = hero.lead.onClick,
                progress = hero.progress,
                remaining = hero.remaining,
                reserveProgress = true,
                progressModifier = Modifier.testTag(HomeBillboardProgressTag),
                modifier = Modifier
                    .width(buttonWidth)
                    .testTag(HomeBillboardPlayTag)
                    .focusKey("play", focusRequester = play, entryEligible = false)
                    .onFocusChanged { if (it.isFocused) onFocused() },
            )
            hero.details?.let { details ->
                KobButton(
                    onClick = details.onClick,
                    style = KobButtonStyle.Ghost,
                    cornerRadiusDp = ButtonRadius.value,
                    modifier = Modifier
                        .width(buttonWidth)
                        .fillMaxHeight()
                        // The backdrop's scrims fade out toward the right; a bright picture there
                        // would swallow a bare outline.
                        .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(ButtonRadius))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(ButtonRadius))
                        .testTag(HomeBillboardDetailsTag)
                        .focusKey("details", entryEligible = false)
                        .onFocusChanged { if (it.isFocused) onFocused() },
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(details.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(details.label, style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                    }
                }
            }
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
        modifier = Modifier.fillMaxWidth(if (phone) 0.72f else 1f).widthIn(max = 440.dp).height(logoHeight),
    )
}

@Composable
private fun Line(text: String, style: TextStyle, color: Color) =
    Text(text, color = color, style = style.copy(shadow = Legible), maxLines = 1, overflow = TextOverflow.Ellipsis)
