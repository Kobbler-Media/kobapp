package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonSize
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.detail.StreamOptionRow
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class WantState { Idle, Sending, Done, Failed }

@Composable
internal fun WantButton(want: WantAction) {
    val colors = KobappTheme.colors
    val scope = rememberCoroutineScope()
    var state by remember(want) { mutableStateOf(WantState.Idle) }
    KobButton(
        onClick = {
            if (state == WantState.Idle || state == WantState.Failed) {
                state = WantState.Sending
                scope.launch {
                    state = try {
                        want.run()
                        WantState.Done
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        WantState.Failed
                    }
                }
            }
        },
        style = KobButtonStyle.Ghost,
        size = KobButtonSize.Prominent,
        modifier = Modifier.focusKey("want"),
    ) {
        Text(
            when (state) {
                WantState.Idle -> "Want"
                WantState.Sending -> "Adding…"
                WantState.Done -> "Wanted"
                WantState.Failed -> "Want failed — retry"
            },
            style = KobappTheme.type.body,
            color = if (state == WantState.Done) colors.warn else colors.textHi,
        )
    }
}

@Composable
internal fun AlternativesSection(
    alternatives: List<StreamOption>,
    accent: Color,
    onPick: (StreamOption) -> Unit,
) {
    val colors = KobappTheme.colors
    val cachedCount = alternatives.count { it.isInstant }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elev2)
            .border(1.dp, colors.lineSoft, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        val label = buildString {
            append("ALTERNATIVE RELEASES")
            if (cachedCount > 0) append(" · ").append(cachedCount).append(" CACHED")
        }
        Text(
            label,
            style = KobappTheme.type.bodySm.copy(letterSpacing = 0.12.em),
            color = colors.textLo,
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            contentPadding = PaddingValues(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.heightIn(max = 240.dp).focusKeyGroup("alternatives"),
        ) {
            items(alternatives, key = { it.id }) { option ->
                StreamOptionRow(option = option, accent = accent, onSelect = { onPick(option) }, modifier = Modifier.focusKey("alt.${option.id}"))
            }
        }
    }
}
