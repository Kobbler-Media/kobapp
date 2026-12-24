package dev.kobbler.kobplayer.ui

import dev.kobbler.kobfocus.LocalFocusVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * A colored duration region on the seek bar (e.g. detected intro/credits).
 *
 * @param startFraction Region start [0..1]
 * @param endFraction Region end [0..1]
 * @param color Fill color; caller bakes alpha
 */
data class SeekBarRegion(
    val startFraction: Float,
    val endFraction: Float,
    val color: Color,
    val mark: RegionMark = RegionMark.Fill,
)

/** [Gap] cuts the bar where playback jumps over a part; [Underline] runs beneath it. */
enum class RegionMark { Fill, Underline, Gap }

// A step lands on 1f exactly, but a live edge that is drawn from a polled buffer is only
// ever nearly there.
private const val AtEndFraction = 0.999f

// Shift turns the ten-second step into a minute.
private const val ShiftSteps = 6

/**
 * Keys that mean "the one you are on" — OK on a remote, Enter on a keyboard, Space where the
 * host treats it as play/pause. A TV remote sends [Key.DirectionCenter] for its middle button
 * and some send [Key.Enter] instead, so both are activate.
 */
internal val ActivateKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar)

/**
 * Slim media seek bar inspired by Spotify/YouTube.
 *
 * Idle: thin 3dp track, no visible thumb.
 * Active (touch/drag): 6dp track with a 14dp thumb dot.
 *
 * @param progress Current progress [0..1], read at draw time so a ticking playhead only redraws
 * @param onSeek Called with the new fraction when the user finishes seeking
 * @param onSeeking Called continuously during drag with the preview fraction
 * @param activeColor Fill color for played portion and thumb
 * @param inactiveColor Track background color
 * @param bufferedProgress Optional buffered amount [0..1] shown as a lighter fill
 * @param chapterMarkers Optional list of fractions [0..1] where chapter markers should be drawn
 * @param regions Optional colored duration regions (drawn behind buffered/progress fills)
 * @param limits The stretch a seek may land in; a programme bar is wider than what can be played
 * @param liveEdge Where live is, marked with a line
 * @param lit A stretch raised out of the bar: the chapter whose card is lit
 * @param restingHandle Shows the handle at all times, not only while the bar is in use
 * @param focusDecoration Applied to the bar so the host app can supply its own focus ring
 * @param dpadStepFraction Fraction moved per LEFT/RIGHT press; 0 disables stepping
 * @param onPastEnd RIGHT pressed with the playhead already at the end. A live tune spends
 *   that press on its channel list, since there is nothing ahead of the live edge to seek
 *   to. Supplying it also makes the bar focusable on its own.
 * @param onActivate OK/Enter pressed while the bar holds focus. A remote lands on the bar,
 *   so the bar carries the transport: this is play/pause. Supplying it also makes the bar
 *   focusable on its own.
 */
@Composable
fun MediaSeekBar(
    progress: () -> Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onSeeking: ((Float) -> Unit)? = null,
    onHover: ((Float?) -> Unit)? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.2f),
    bufferedColor: Color = Color.White.copy(alpha = 0.35f),
    bufferedProgress: Float = 0f,
    chapterMarkers: List<Float> = emptyList(),
    regions: List<SeekBarRegion> = emptyList(),
    idleTrackHeight: Dp = 3.dp,
    activeTrackHeight: Dp = 6.dp,
    thumbRadius: Dp = 7.dp,
    touchHeight: Dp = 28.dp,
    handleColor: Color = activeColor,
    restingHandle: Boolean = false,
    limits: ClosedFloatingPointRange<Float> = 0f..1f,
    liveEdge: Float? = null,
    lit: ClosedFloatingPointRange<Float>? = null,
    focusDecoration: Modifier = Modifier,
    dpadStepFraction: Float = 0f,
    onPastEnd: (() -> Unit)? = null,
    onActivate: (() -> Unit)? = null,
    description: String = "Seek",
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var isHovered by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    var keyFraction by remember { mutableStateOf<Float?>(null) }

    val focusShown = isFocused && LocalFocusVisibility.current.visible
    val visuallyActive = isDragging || isHovered || focusShown
    val trackHeight by animateDpAsState(
        targetValue = if (visuallyActive) activeTrackHeight else idleTrackHeight,
        animationSpec = tween(150),
    )
    val currentThumbRadius by animateDpAsState(
        targetValue = if (visuallyActive || restingHandle) thumbRadius else 0.dp,
        animationSpec = tween(150),
    )

    fun displayFraction() = keyFraction ?: if (isDragging) dragFraction else progress().coerceIn(0f, 1f)
    val onHoverState by rememberUpdatedState(onHover)
    val onSeekState by rememberUpdatedState(onSeek)
    val onSeekingState by rememberUpdatedState(onSeeking)
    val onActivateState by rememberUpdatedState(onActivate)
    val limitsState by rememberUpdatedState(limits)

    // A held D-pad direction fires one key event per repeat, so the seek is committed
    // once the presses stop rather than on every step.
    LaunchedEffect(keyFraction) {
        val target = keyFraction ?: return@LaunchedEffect
        delay(400)
        onSeekState(target)
        keyFraction = null
    }

    // Touch target is larger than visual track for easy grabbing
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
            .semantics { contentDescription = description }
            .then(focusDecoration)
            .onFocusChanged { isFocused = it.isFocused }
            .then(
                if (dpadStepFraction > 0f || onPastEnd != null || onActivateState != null) {
                    Modifier
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            // Left unanswered, the middle button was dropped on the floor here: the
                            // bar consumes LEFT/RIGHT and the overlay's own Enter handler only runs
                            // while the surface itself holds focus, which the bar now takes.
                            if (event.key in ActivateKeys) {
                                val activate = onActivateState ?: return@onKeyEvent false
                                activate()
                                return@onKeyEvent true
                            }
                            val base = keyFraction ?: displayFraction()
                            val jump = when (event.key) {
                                Key.MoveHome -> limits.start
                                Key.MoveEnd -> limits.endInclusive
                                else -> null
                            }
                            if (jump != null && dpadStepFraction > 0f) {
                                keyFraction = jump
                                onSeeking?.invoke(jump)
                                return@onKeyEvent true
                            }
                            val forward = when (event.key) {
                                Key.DirectionLeft -> false
                                Key.DirectionRight -> true
                                else -> return@onKeyEvent false
                            }
                            val past = onPastEnd
                            if (forward && past != null && base >= limits.endInclusive * AtEndFraction) {
                                past()
                                return@onKeyEvent true
                            }
                            if (dpadStepFraction <= 0f) return@onKeyEvent false
                            val step = if (event.isShiftPressed) dpadStepFraction * ShiftSteps else dpadStepFraction
                            val next = (base + if (forward) step else -step).coerceIn(limits)
                            keyFraction = next
                            onSeeking?.invoke(next)
                            true
                        }
                        .focusable()
                } else {
                    Modifier
                },
            )
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSeekState((offset.x / size.width).coerceIn(limitsState))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width).coerceIn(limitsState)
                        onSeekingState?.invoke(dragFraction)
                    },
                    onDragEnd = {
                        isDragging = false
                        onSeekState(dragFraction)
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                    onHorizontalDrag = { change, _ ->
                        dragFraction = (change.position.x / size.width).coerceIn(limitsState)
                        onSeekingState?.invoke(dragFraction)
                    },
                )
            }
            // Mouse hover: report fraction so callers can show a thumbnail preview.
            // Touch is excluded — finger contact would otherwise emit hover during taps.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val isMouse = event.changes.any { it.type == PointerType.Mouse }
                        if (!isMouse) continue
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> {
                                val pos = event.changes.firstOrNull()?.position ?: continue
                                val fraction = (pos.x / size.width).coerceIn(0f, 1f)
                                isHovered = true
                                onHoverState?.invoke(fraction)
                            }
                            PointerEventType.Exit -> {
                                isHovered = false
                                onHoverState?.invoke(null)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight),
        ) {
            val trackH = size.height
            val cr = CornerRadius(trackH / 2, trackH / 2)
            val width = size.width

            // Inactive track
            drawRoundRect(
                color = inactiveColor,
                size = Size(width, trackH),
                cornerRadius = cr,
            )

            // Colored duration regions (behind buffered/progress so played portion paints over them)
            for (region in regions) {
                if (region.mark != RegionMark.Fill) continue
                val start = region.startFraction.coerceIn(0f, 1f)
                val end = region.endFraction.coerceIn(0f, 1f)
                if (end <= start) continue
                drawRect(
                    color = region.color,
                    topLeft = Offset(width * start, 0f),
                    size = Size(width * (end - start), trackH),
                )
            }

            val from = width * limits.start
            // Buffered progress
            if (bufferedProgress > 0f) {
                drawRoundRect(
                    color = bufferedColor,
                    topLeft = Offset(from, 0f),
                    size = Size((width * bufferedProgress.coerceIn(0f, 1f) - from).coerceAtLeast(0f), trackH),
                    cornerRadius = cr,
                )
            }

            // Active progress
            val activeWidth = width * displayFraction()
            if (activeWidth > from) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(from, 0f),
                    size = Size(activeWidth - from, trackH),
                    cornerRadius = cr,
                )
            }

            // Chapter markers — thin vertical ticks at chapter boundaries
            if (chapterMarkers.isNotEmpty()) {
                val markerColor = Color.White.copy(alpha = 0.4f)
                val markerWidth = 1.5f
                for (marker in chapterMarkers) {
                    if (marker <= 0f || marker >= 1f) continue
                    val x = width * marker
                    drawRect(
                        color = markerColor,
                        topLeft = Offset(x - markerWidth / 2, 0f),
                        size = Size(markerWidth, trackH),
                    )
                }
            }

            for (region in regions) {
                val start = width * region.startFraction.coerceIn(0f, 1f)
                val length = width * region.endFraction.coerceIn(0f, 1f) - start
                if (length <= 0f) continue
                when (region.mark) {
                    RegionMark.Fill -> Unit
                    RegionMark.Underline -> drawRect(region.color, Offset(start, trackH + 3.dp.toPx()), Size(length, 3.dp.toPx()))
                    RegionMark.Gap -> {
                        drawRect(Color.Black.copy(alpha = 0.85f), Offset(start, 0f), Size(length, trackH))
                        for (x in listOf(start, start + length)) drawRect(region.color, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), trackH))
                    }
                }
            }

            if (lit != null) {
                val rise = 4.dp.toPx()
                drawRoundRect(
                    color = handleColor,
                    topLeft = Offset(width * lit.start, -rise),
                    size = Size(width * (lit.endInclusive - lit.start), trackH + rise * 2),
                    cornerRadius = CornerRadius(rise, rise),
                )
            }

            if (liveEdge != null) {
                val rise = 6.dp.toPx()
                drawRect(activeColor, Offset(width * liveEdge.coerceIn(0f, 1f) - 1.5.dp.toPx(), -rise), Size(3.dp.toPx(), trackH + rise * 2))
            }

            // Thumb dot. Under a remote it is also the focus indicator: the bar spans
            // the whole player, so ringing the control would draw a box around the
            // screen instead of pointing at the part that actually moves.
            val thumbR = currentThumbRadius.toPx()
            if (thumbR > 0f) {
                val centre = Offset(activeWidth.coerceIn(thumbR, width - thumbR), trackH / 2)
                if (focusShown) {
                    drawCircle(color = handleColor.copy(alpha = 0.28f), radius = thumbR * 2.4f, center = centre)
                    drawCircle(color = handleColor.copy(alpha = 0.5f), radius = thumbR * 1.6f, center = centre)
                }
                drawCircle(color = handleColor, radius = thumbR, center = centre)
            }
        }
    }
}
