package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.app.ui.navigation.LocalArrowInterceptors
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

/**
 * The menu as a list to put in order: dragged by its handle, or with a remote or keyboard picked up
 * with OK, moved with up and down, and dropped with OK or Back. Saved once, where a row is let go.
 */
@Composable
internal fun MenuRows(
    pages: List<Pair<MenuEntry, Destination.Tab>>,
    formFactor: FormFactor,
    onReorder: (List<String>) -> Unit,
    onShow: (id: String, on: Boolean) -> Unit,
) {
    val colors = KobappTheme.colors
    var rows by remember { mutableStateOf(pages) }
    LaunchedEffect(pages) { rows = pages }
    var held by remember { mutableStateOf<String?>(null) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowPx by remember { mutableIntStateOf(0) }
    val saved by rememberUpdatedState(pages)
    val reorder by rememberUpdatedState(onReorder)

    fun move(id: String, by: Int) {
        val from = rows.indexOfFirst { it.first.id == id }
        rows = rows.moved(from, from + by)
    }

    fun commit() {
        val ids = rows.map { it.first.id }
        if (ids != saved.map { it.first.id }) reorder(ids)
    }

    fun drop() {
        held = null
        commit()
    }

    val arrows = LocalArrowInterceptors.current
    DisposableEffect(arrows, held) {
        val id = held
        val onArrow = { key: Key ->
            when (key) {
                Key.DirectionUp -> move(id!!, -1)
                Key.DirectionDown -> move(id!!, 1)
            }
            true
        }
        if (id != null) arrows.claim(onArrow)
        onDispose { arrows.release(onArrow) }
    }
    InterceptBack(enabled = held != null, onBack = ::drop)

    Column(
        Modifier
            .fillMaxWidth()
            .focusKeyGroup("menu")
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elev1)
            .border(1.dp, colors.lineSoft, RoundedCornerShape(12.dp))
            .padding(6.dp),
    ) {
        rows.forEachIndexed { index, (entry, tab) ->
            key(entry.id) {
                val id = entry.id
                val view = remember { BringIntoViewRequester() }
                if (held == id) LaunchedEffect(index) { view.bringIntoView() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .bringIntoViewRequester(view)
                        .onSizeChanged { rowPx = it.height }
                        .zIndex(if (dragged == id) 1f else 0f)
                        .graphicsLayer { translationY = if (dragged == id) dragOffset else 0f }
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (held == id || dragged == id) colors.elev3 else colors.elev1),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .semantics(mergeDescendants = true) {
                                if (held == id) stateDescription = "Picked up"
                                customActions = listOf(
                                    CustomAccessibilityAction("Move up") { move(id, -1); commit(); true },
                                    CustomAccessibilityAction("Move down") { move(id, 1); commit(); true },
                                )
                            }
                            .then(
                                if (formFactor == FormFactor.Phone) {
                                    Modifier
                                } else {
                                    Modifier
                                        .focusKey("menu.$id")
                                        .tvAutoGlow(cornerRadiusDp = 8f, scale = TvFocusScale.None)
                                        .clickable { if (held == id) drop() else held = id }
                                },
                            )
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.DragHandle,
                            contentDescription = null,
                            tint = if (held == id) colors.accSet else colors.textLo,
                            modifier = Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .pointerInput(id) {
                                    detectVerticalDragGestures(
                                        onDragStart = { held = null; dragged = id; dragOffset = 0f },
                                        onDragEnd = { dragged = null; commit() },
                                        onDragCancel = { dragged = null; rows = saved },
                                    ) { change, dy ->
                                        change.consume()
                                        dragOffset += dy
                                        val at = rows.indexOfFirst { it.first.id == id }
                                        if (dragOffset > rowPx / 2f && at < rows.lastIndex) {
                                            move(id, 1)
                                            dragOffset -= rowPx
                                        } else if (dragOffset < -rowPx / 2f && at > 0) {
                                            move(id, -1)
                                            dragOffset += rowPx
                                        }
                                    }
                                }
                                .padding(12.dp)
                                .size(20.dp),
                        )
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = if (entry.hidden) colors.textLo else colors.textMd,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            tab.title,
                            color = if (entry.hidden) colors.textLo else colors.textHi,
                            style = KobappTheme.type.body,
                        )
                    }
                    Box(
                        Modifier
                            .focusKey("menu-show.$id")
                            .tvAutoGlow(cornerRadiusDp = 8f, scale = TvFocusScale.None)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics(mergeDescendants = true) { contentDescription = "Show ${tab.title}" }
                            .clickable { onShow(id, entry.hidden) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Switch(
                            checked = !entry.hidden,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = colors.accSet,
                                checkedThumbColor = colors.bg,
                                uncheckedTrackColor = colors.elev3,
                                uncheckedThumbColor = colors.textMd,
                                uncheckedBorderColor = colors.line,
                            ),
                        )
                    }
                }
            }
        }
    }
}
