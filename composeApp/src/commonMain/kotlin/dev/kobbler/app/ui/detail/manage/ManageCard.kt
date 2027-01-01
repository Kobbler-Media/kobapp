package dev.kobbler.app.ui.detail.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.detail.KidsAccessState
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

private val CardMinWidth = 380.dp
private val CardGap = 16.dp

/** Cards side by side as the width allows, each row starting level. */
@Composable
internal fun ManageGrid(modifier: Modifier = Modifier, cards: @Composable () -> Unit) {
    Layout(cards, modifier.fillMaxWidth().focusKeyGroup("manage").focusGroup()) { measurables, constraints ->
        val gap = CardGap.roundToPx()
        val columns = ((constraints.maxWidth + gap) / (CardMinWidth.roundToPx() + gap)).coerceAtLeast(1)
        val width = (constraints.maxWidth - gap * (columns - 1)) / columns
        val rows = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }.chunked(columns)
        val heights = rows.map { row -> row.maxOf { it.height } }
        layout(constraints.maxWidth, heights.sum() + gap * (rows.size - 1).coerceAtLeast(0)) {
            var y = 0
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { c, card -> card.placeRelative(c * (width + gap), y) }
                y += heights[r] + gap
            }
        }
    }
}

@Composable
internal fun ManageCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = KobappTheme.colors
    val shape = RoundedCornerShape(KobappTheme.dimens.r3)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.elev1)
            .border(1.dp, colors.lineSoft, shape)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = KobappTheme.type.body.copy(fontWeight = FontWeight.Bold), color = colors.textHi)
        content()
    }
}

@Composable
internal fun ManageNote(text: String) = Text(text, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textMd)

@Composable
internal fun ManageButtons(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
internal fun ManageButton(key: String, label: String, onClick: () -> Unit, enabled: Boolean = true) = KobButton(
    text = label,
    onClick = onClick,
    enabled = enabled,
    size = if (LocalFormFactor.current == FormFactor.Desktop) KobButtonSize.Small else KobButtonSize.Default,
    modifier = Modifier.focusKey(key, entryEligible = false),
)

@Composable
internal fun KidsCard(kids: KidsAccessState) = ManageCard("Kids profiles") {
    ManageNote(if (kids.shown) "Shown on kids profiles" else "Hidden from kids profiles")
    ManageButtons { ManageButton("kids", kids.choiceLabel, { kids.picking = true }) }
}
