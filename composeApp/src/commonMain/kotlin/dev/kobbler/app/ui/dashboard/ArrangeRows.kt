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
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.IconBtn
import dev.kobbler.app.ui.components.TvFocusScale
import dev.kobbler.app.ui.components.tvAutoGlow
import dev.kobbler.app.ui.navigation.InterceptBack
import dev.kobbler.app.ui.navigation.LocalArrowInterceptors
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

internal class ArrangedRow(
    val id: String,
    val title: String,
    val hidden: Boolean,
    val icon: ImageVector? = null,
    /** For a row that can be taken away altogether. */
    val onRemove: (() -> Unit)? = null,
)

/**
 * Rows to put in order, each of which can be hidden: dragged by its handle, or with a remote or keyboard picked up
 * with OK, moved with up and down, and dropped with OK or Back. Saved once, where a row is let go.
 */
@Composable
internal fun ArrangeRows(
    rows: List<ArrangedRow>,
    formFactor: FormFactor,
    onReorder: (List<String>) -> Unit,
    onShow: (id: String, on: Boolean) -> Unit,
) {
    val colors = KobappTheme.colors
    val given = rows
    var rows by remember { mutableStateOf(given) }
    LaunchedEffect(given) { rows = given }
    var held by remember { mutableStateOf<String?>(null) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowPx by remember { mutableIntStateOf(0) }
    val saved by rememberUpdatedState(given)
    val reorder by rememberUpdatedState(onReorder)

    fun move(id: String, by: Int) {
        val from = rows.indexOfFirst { it.id == id }
        rows = rows.moved(from, from + by)
    }

    fun commit() {
        val ids = rows.map { it.id }
        if (ids != saved.map { it.id }) reorder(ids)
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
        rows.forEachIndexed { index, row ->
            key(row.id) {
                val id = row.id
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
                                        val at = rows.indexOfFirst { it.id == id }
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
                        row.icon?.let {
                            Icon(it, null, tint = if (row.hidden) colors.textLo else colors.textMd, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(14.dp))
                        }
                        Text(
                            row.title,
                            color = if (row.hidden) colors.textLo else colors.textHi,
                            style = KobappTheme.type.body,
                        )
                    }
                    row.onRemove?.let { IconBtn(Icons.Outlined.Delete, "Delete ${row.title}", focusKey = "menu-remove.$id", tint = colors.textLo, onClick = it) }
                    Box(
                        Modifier
                            .focusKey("menu-show.$id")
                            .tvAutoGlow(cornerRadiusDp = 8f, scale = TvFocusScale.None)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics(mergeDescendants = true) { contentDescription = "Show ${row.title}" }
                            .clickable { onShow(id, row.hidden) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Switch(
                            checked = !row.hidden,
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
