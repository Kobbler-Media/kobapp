package dev.kobbler.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalFormFactor
import dev.kobbler.app.ui.components.rememberTvFocusState
import dev.kobbler.app.ui.components.tvClickable
import dev.kobbler.app.ui.components.tvFocusGlow
import dev.kobbler.kobfocus.focusKey

enum class PageTab(val label: String) { Episodes("Episodes"), Overview("Overview"), Manage("Manage") }

/** On a remote focus alone switches, as it does between seasons. */
@Composable
internal fun PageTabs(tabs: List<PageTab>, selected: PageTab, onSelected: (PageTab) -> Unit, modifier: Modifier = Modifier) {
    val entry = remember { FocusRequester() }
    val tv = LocalFormFactor.current == FormFactor.TV
    val colors = KobappTheme.colors
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(colors.lineSoft))
        Row(
            Modifier.rowEndsHere().focusProperties { onEnter = { entry.requestFocus() } }.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEach { tab ->
                val active = tab == selected
                val focus = rememberTvFocusState()
                Column(
                    Modifier
                        .focusKey("tab.${tab.name}", entryEligible = false)
                        .then(if (active) Modifier.focusRequester(entry) else Modifier)
                        .tvFocusGlow(focus, cornerRadiusDp = 8f, scale = 1.02f)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .onFocusChanged { if (it.isFocused && tv) onSelected(tab) }
                        .tvClickable(focus) { onSelected(tab) }
                        .semantics { role = Role.Tab; this.selected = active }
                        .width(IntrinsicSize.Max),
                ) {
                    Text(
                        tab.label,
                        style = KobappTheme.type.body.copy(fontWeight = FontWeight.SemiBold),
                        color = if (active) colors.textHi else colors.textLo,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (active) colors.action else Color.Transparent))
                }
            }
        }
    }
}
