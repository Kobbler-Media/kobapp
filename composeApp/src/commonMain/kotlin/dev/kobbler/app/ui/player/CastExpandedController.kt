package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.BackHandler
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.FadeInImage
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.kobChromeInsets
import dev.kobbler.app.ui.navigation.backInput
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

@Composable
fun CastExpandedController(
    session: CastSessionDto,
    posterUrl: String?,
    backdropUrl: String?,
    controls: CastControls,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectSubtitle: (Int?) -> Unit = {},
    onSelectAudio: (Int) -> Unit = {},
) {
    val colors = KobappTheme.colors
    BackHandler(onBack = onCollapse)
    BoxWithConstraints(
        modifier = modifier
            .focusKeyGroup("cast-expanded")
            .backInput { onCollapse(); true }
            .fillMaxSize()
            .background(colors.bg)
            .pointerInput(Unit) { detectTapGestures {} }
            .windowInsetsPadding(kobChromeInsets),
    ) {
        val art = castArt(posterUrl, backdropUrl)
        // Lying down there is no height for the picture above the controls.
        val sideBySide = maxWidth > maxHeight && maxHeight < 560.dp
        Column(Modifier.widthIn(max = if (sideBySide) 960.dp else 480.dp).fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                CastTransportButton("collapse", Icons.Rounded.KeyboardArrowDown, "Collapse", colors.textHi, 28.dp, onCollapse, size = 48.dp)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CastDeviceLine(session) }
                Spacer(Modifier.size(48.dp))
            }
            if (sideBySide) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(0.8f).padding(top = 8.dp)) {
                        Art(art, maxHeight = 200.dp)
                        Titles(session)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Controls(session, controls, onSelectSubtitle, onSelectAudio, lowScreen = true) }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    Spacer(Modifier.height(8.dp))
                    Art(art, maxHeight = 320.dp)
                    Titles(session)
                    Controls(session, controls, onSelectSubtitle, onSelectAudio, lowScreen = false)
                }
            }
        }
    }
}

@Composable
private fun Art(art: CastArt?, maxHeight: Dp) {
    val colors = KobappTheme.colors
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .testTag(CastArtTag)
                .then(if (art?.tall == true) Modifier.height(maxHeight) else Modifier.fillMaxWidth())
                .aspectRatio(art?.aspect ?: (16f / 9f))
                .clip(RoundedCornerShape(12.dp))
                .background(colors.elev2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Cast, contentDescription = null, tint = colors.accCal, modifier = Modifier.size(48.dp))
            if (art != null) FadeInImage(model = art.url, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Titles(session: CastSessionDto) {
    val colors = KobappTheme.colors
    val type = KobappTheme.type
    Spacer(Modifier.height(12.dp))
    Text(session.mediaTitle.ifBlank { "Now casting" }, style = type.h2, color = colors.textHi, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (!session.subtitle.isNullOrBlank()) {
        Text(session.subtitle, style = type.body, color = colors.textLo, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Controls(
    session: CastSessionDto,
    controls: CastControls,
    onSelectSubtitle: (Int?) -> Unit,
    onSelectAudio: (Int) -> Unit,
    lowScreen: Boolean,
) {
    val colors = KobappTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
            session.skip?.let { CastSkipButton(it, controls.onSeekTo) }
        }
        CastSeekRow(session.positionMs, session.durationMs, controls.onSeekTo, Modifier.padding(horizontal = 8.dp))
        Row(
            Modifier.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            CastJumpButton(session, forward = false, controls.onSeekTo)
            CastPlayDisc(session.isPlaying, 62.dp, controls.onPlayPause)
            CastJumpButton(session, forward = true, controls.onSeekTo)
        }
        controls.volume?.let { CastVolume(it, controls.onVolume, Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
        session.tracks?.let { CastTrackMenus(it, onSelectSubtitle, onSelectAudio) }
        Spacer(Modifier.height(12.dp))
        FlowRow(
            maxItemsInEachRow = if (lowScreen) 2 else 1,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WideButton(controls.hereLabel, colors.accCal, colors.bg, "here", controls.onPlayHere, Modifier.weight(1f))
            WideButton("Stop casting", colors.elev2, colors.textHi, "stop", controls.onStop, Modifier.weight(1f))
        }
    }
}

@Composable
private fun WideButton(text: String, fill: Color, ink: Color, key: String, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier.focusKey(key).heightIn(min = 50.dp).tvAutoGlow(cornerRadiusDp = 999f, scale = 1.02f)
            .clip(CircleShape).background(fill).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold), color = ink)
    }
}
