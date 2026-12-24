package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LiveClashNotice
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.kobfocus.focusKey

@Composable
internal fun TunerNotice(
    notice: LiveClashNotice,
    busy: Boolean,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onIgnore: () -> Unit,
    onRecordAlternative: (String) -> Unit,
) {
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    val start = parseLiveInstant(notice.guide.startTime)?.localHhMm()
    Column(
        verticalArrangement = Arrangement.spacedBy(dimens.s2),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(lerp(colors.elev1, colors.accNotif, 0.10f))
            .border(1.dp, lerp(colors.line, colors.accNotif, 0.35f), RoundedCornerShape(13.dp))
            .padding(dimens.s3),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.s3),
        ) {
            Icon(
                Icons.Outlined.Schedule,
                contentDescription = null,
                tint = colors.accNotif,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (start != null) {
                        "${notice.guide.title} starts at $start and every tuner is busy"
                    } else {
                        "${notice.guide.title} is on and every tuner is busy"
                    },
                    style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textHi,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(notice.reason, style = KobappTheme.type.caption, color = colors.textMd)
            }
            if (!compact) {
                TunerNoticeActions(notice, busy, accent, onIgnore, onRecordAlternative)
            }
        }
        if (compact) {
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.s2)) {
                TunerNoticeActions(notice, busy, accent, onIgnore, onRecordAlternative)
            }
        }
    }
}

@Composable
private fun TunerNoticeActions(
    notice: LiveClashNotice,
    busy: Boolean,
    accent: Color,
    onIgnore: () -> Unit,
    onRecordAlternative: (String) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s2),
    ) {
        KobButton(
            text = "Ignore",
            onClick = onIgnore,
            style = KobButtonStyle.Ghost,
            modifier = Modifier.focusKey("notice.ignore", entryEligible = false),
        )
        val alternative = notice.alternative
        if (alternative != null) {
            val at = parseLiveInstant(alternative.startTime)?.localHhMm()
            KobButton(
                text = if (at != null) "Record the $at" else "Record the later airing",
                onClick = { onRecordAlternative(alternative.id) },
                style = KobButtonStyle.Accent,
                accent = accent,
                enabled = !busy,
                modifier = Modifier.focusKey("notice.record", entryEligible = false),
            )
        }
    }
}
