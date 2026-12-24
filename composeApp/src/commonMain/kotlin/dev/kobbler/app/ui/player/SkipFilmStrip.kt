package dev.kobbler.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kobbler.app.theme.KobappTheme
import kotlin.math.ceil

private val HandleWidth = 11.dp
private val HandleTouch = 48.dp

/** One stretch of the file as pictures, with a handle at each end of the part. */
@Composable
internal fun SkipFilmStrip(editor: SkipEditorState, cues: List<ThumbnailCue>, playheadMs: State<Long>, height: Dp, handles: Boolean) {
    val part = editor.part ?: return
    val view = editor.view
    val colors = playerColors()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 26.dp).height(height)) {
        val wide = maxWidth
        val width = constraints.maxWidth.toFloat()
        val start = view.fraction(part.start)
        val end = view.fraction(part.end)
        Pictures(view, cues, height, wide)
        Box(
            Modifier.fillMaxSize().drawBehind {
                val dim = colors.scrim.copy(alpha = 0.66f)
                drawRect(dim, size = size.copy(width = size.width * start))
                drawRect(dim, topLeft = Offset(size.width * end, 0f), size = size.copy(width = size.width * (1 - end)))
                val line = 3.dp.toPx()
                drawRect(colors.accent, Offset(size.width * start, line / 2), Size(size.width * (end - start), size.height - line), style = Stroke(line))
                val at = view.fraction(playheadMs.value / 1000.0)
                if (at > 0f && at < 1f) drawRect(colors.primary, Offset(size.width * at - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
            },
        )
        for (edge in PartEdge.entries) {
            val held = edge == editor.edge && (handles || (editor.step == EditStep.Start && edge == PartEdge.Start) || (editor.step == EditStep.End && edge == PartEdge.End))
            Handle(editor, part, edge, if (edge == PartEdge.Start) start else end, width, wide, height, held, handles)
        }
    }
}

@Composable
private fun Pictures(view: StripView, cues: List<ThumbnailCue>, height: Dp, wide: Dp) {
    val each = height * 16 / 9
    val count = ceil(wide / each).toInt().coerceAtLeast(1)
    Row(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(KobappTheme.colors.elev1)) {
        if (cues.isEmpty()) return@Row
        for (i in 0 until count) {
            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds(), contentAlignment = Alignment.Center) {
                ThumbnailFrame(cues, ((view.from + (i + 0.5) * view.length / count) * 1000).toLong(), each, Modifier.requiredWidth(each))
            }
        }
    }
}

@Composable
private fun Handle(editor: SkipEditorState, part: SkipPart, edge: PartEdge, fraction: Float, width: Float, wide: Dp, height: Dp, held: Boolean, draggable: Boolean) {
    val colors = playerColors()
    val time = exactClock(part.edge(edge))
    val name = if (edge == PartEdge.Start) "Start" else "End"
    val now by rememberUpdatedState(part)
    Box(
        Modifier.offset(x = wide * fraction - HandleTouch / 2).size(HandleTouch, height).semantics {
            contentDescription = "$name of ${segmentName(part.type).lowercase()}"
            stateDescription = time
        }.then(
            if (!draggable) Modifier else Modifier.pointerInput(editor, edge) {
                var at = 0.0
                detectHorizontalDragGestures(onDragStart = { editor.hold(edge); at = now.edge(edge) }) { change, by ->
                    change.consume()
                    at += by / width * editor.view.length
                    editor.moveTo(at, slides = false)
                }
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.requiredHeight(height + 8.dp).width(HandleWidth).background(if (held) colors.primary else colors.accent, RoundedCornerShape(50)))
        if (held) Text(
            time, style = KobappTheme.type.bodySm.copy(fontWeight = FontWeight.SemiBold), color = colors.onPrimary, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.TopCenter).wrapContentSize(unbounded = true).offset(y = -(27.dp)).background(colors.primary, RoundedCornerShape(5.dp)).padding(horizontal = 7.dp, vertical = 1.dp),
        )
    }
}

/** Where the strip is in the whole file, and every other part of it. */
@Composable
internal fun SkipFileMap(editor: SkipEditorState) {
    val colors = playerColors()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("0:00", style = KobappTheme.type.caption, color = colors.primaryDim)
        Box(Modifier.weight(1f).height(11.dp).drawBehind {
            val whole = editor.duration.coerceAtLeast(1.0)
            val bar = 4.dp.toPx()
            val top = (size.height - bar) / 2
            fun stretch(from: Double, to: Double, least: Float) = (from / whole * size.width).toFloat() to ((to - from) / whole * size.width).toFloat().coerceAtLeast(least)
            drawRoundRect(colors.seekBarInactive, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
            for (part in editor.parts) {
                val (x, w) = stretch(part.start, part.end, bar)
                drawRoundRect(colors.accent, Offset(x, top), Size(w, bar), CornerRadius(bar / 2))
            }
            val (x, w) = stretch(editor.view.from, editor.view.to, 14.dp.toPx())
            drawRoundRect(colors.primary, Offset(x, 0f), Size(w, size.height), CornerRadius(3.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        })
        Text(exactClock(editor.duration), style = KobappTheme.type.caption, color = colors.primaryDim)
    }
}
