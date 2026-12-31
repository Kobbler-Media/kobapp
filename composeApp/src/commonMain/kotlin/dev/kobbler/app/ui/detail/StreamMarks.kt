package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.ui.player.isInstant

/** One copy the viewer said is bad, or took that back for. */
@Immutable
class StreamReport(val option: StreamOption, val bad: Boolean)

/** What has been flagged since the panel opened. */
@Stable
internal class StreamMarks {
    private val changed = mutableStateMapOf<String, StreamReport>()

    fun isBad(option: StreamOption): Boolean = changed[option.id]?.bad ?: option.reportedBad

    fun flip(option: StreamOption) {
        val bad = !isBad(option)
        if (bad == option.reportedBad) changed.remove(option.id) else changed[option.id] = StreamReport(option, bad)
    }

    fun reports(): List<StreamReport> = changed.values.toList()
}

internal fun StreamOption.sameCopyAs(other: StreamOption?): Boolean =
    other != null && (id == other.id || (releaseKey != null && releaseKey == other.releaseKey && fileId == other.fileId))

/** What plays next when the copy playing was marked: the first after it that is ready, else the first ready one at all. */
internal fun List<StreamOption>.takeOverFrom(playing: StreamOption?, marks: StreamMarks): StreamOption? {
    val at = indexOfFirst { it.sameCopyAs(playing) }
    if (at < 0 || this[at].reportedBad || !marks.isBad(this[at])) return null
    val marked = this[at].releaseId
    fun fits(option: StreamOption) = option.isInstant && option.releaseId != marked && !marks.isBad(option)
    return drop(at + 1).firstOrNull(::fits) ?: take(at).firstOrNull(::fits)
}
