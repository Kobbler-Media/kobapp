package dev.kobbler.app.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class EditStep { Pick, Start, End, Done, Add }

private const val TryLeadSeconds = 3.0
private const val TryTailMs = 4_000L
private const val SeekSettleMs = 120L

/** The parts as they are being changed. Nothing leaves here until Save. */
@Stable
internal class SkipEditorState(val target: SkipTarget, val duration: Double, private val openedAt: Double, private val steps: Boolean, private val player: EditorPlayer) {
    var saved by mutableStateOf<List<SkipPart>?>(null)
        private set
    var parts by mutableStateOf<List<SkipPart>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var step by mutableStateOf(EditStep.Start)
        private set
    var edge by mutableStateOf(PartEdge.Start)
        private set
    var view by mutableStateOf(StripView(0.0, 1.0))
        private set
    /** Where the picture is, while no handle holds it. */
    var trying by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false)
    private var nextKey = 1_000

    val part: SkipPart? get() = parts.getOrNull(index)
    val emptied: Boolean get() = parts.isEmpty() && !saved.isNullOrEmpty()

    fun loaded(from: List<SkipPart>) {
        saved = from
        parts = from
        if (from.isEmpty()) step = EditStep.Add
        else focus(nearestPart(from, openedAt), if (steps) EditStep.Pick else EditStep.Start)
    }

    fun focus(to: Int, at: EditStep = step) {
        index = to.coerceIn(0, (parts.size - 1).coerceAtLeast(0))
        val on = part ?: return
        view = viewOf(on, duration)
        step = at
        edge = if (at == EditStep.End) PartEdge.End else PartEdge.Start
        stopAt(on.edge(edge))
    }

    fun hold(at: PartEdge) {
        edge = at
        step = if (at == PartEdge.End) EditStep.End else EditStep.Start
        part?.let { stopAt(it.edge(at)) }
    }

    fun focusEnd() = focus(index, EditStep.End)

    fun done() {
        player.pause()
        step = EditStep.Done
    }

    fun toggleAdding() {
        step = if (step == EditStep.Add && parts.isNotEmpty()) (if (steps) EditStep.Pick else EditStep.Start) else EditStep.Add
    }

    fun add(type: String) {
        val new = newPart(nextKey++, type, openedAt, duration)
        if (clashes(new, parts)) {
            message = "There is already one of those here"
            return
        }
        parts = (parts + new).sortedBy { it.start }
        focus(parts.indexOf(new), EditStep.Start)
    }

    fun remove() {
        val gone = part ?: return
        parts = parts - gone
        if (parts.isEmpty()) step = EditStep.Add else focus(index, if (steps) EditStep.Pick else EditStep.Start)
        message = "${segmentName(gone.type)} removed. Save to keep the change"
    }

    /** [slides] keeps the strip under a handle moved by keys; under a finger it has to stay still. */
    fun moveTo(at: Double, slides: Boolean = true) {
        val on = part ?: return
        val moved = moveEdge(on, parts, edge, at, duration)
        parts = parts.map { if (it.key == on.key) moved else it }
        if (slides) view = view.keeping(moved.edge(edge), duration)
        stopAt(moved.edge(edge))
    }

    fun nudge(by: Double) {
        part?.let { moveTo(it.edge(edge) + by) }
    }

    fun setHere() = moveTo(player.position())

    fun togglePlay() {
        trying = false
        if (player.isPlaying()) player.pause() else player.play()
    }

    fun tryIt() {
        val on = part ?: return
        trying = true
        player.seek(maxOf(0.0, on.start - TryLeadSeconds))
        player.play()
    }

    /** The skip as the viewer will see it: a few seconds, the jump, a few more. */
    suspend fun followTry() {
        val on = part ?: return
        while (player.position() < on.start) delay(100)
        player.seek(on.end)
        delay(TryTailMs)
        player.pause()
        trying = false
    }

    private fun stopAt(seconds: Double) {
        trying = false
        player.pause()
        player.show(seconds)
    }
}

/** The player as the editor drives it. A dragged handle asks for a frame far faster than one can be decoded, so only the last is fetched. */
internal class EditorPlayer(private val player: Player, private val timeline: PlayerTimeline, private val scope: CoroutineScope) {
    private var asked: Job? = null

    fun position(): Double = timeline.toAbsoluteMs(player.currentMs.value) / 1000.0
    fun isPlaying() = player.isPlaying.value
    fun play() = player.play()
    fun pause() = player.pause()

    fun seek(seconds: Double) {
        asked?.cancel()
        player.seekTo(timeline.toPlayerMs((seconds * 1000).toLong()))
    }

    fun show(seconds: Double) {
        asked?.cancel()
        asked = scope.launch {
            delay(SeekSettleMs)
            player.seekTo(timeline.toPlayerMs((seconds * 1000).toLong()))
        }
    }
}
