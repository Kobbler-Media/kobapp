package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.LiveGuideChannel
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val PageLength = 6.hours
private val RetryAfter = 15.seconds
// Enough past to show how far into a programme the viewer is.
private val Behind = 30.minutes
/** How far the clock may leave the first page behind before the guide starts again from now. */
internal val GuideStaleAfter = 4.hours

/** The guide in pages of hours, fetched as they come near the screen and laid out off the main thread. */
@Stable
internal class GuideFeed(now: Instant, private val load: suspend (from: Instant, to: Instant) -> List<LiveGuideChannel>) {
    var origin by mutableStateOf(originFor(now))
        private set
    var rows by mutableStateOf<List<GuideRow>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    private val pages = mutableMapOf<Int, List<LiveGuideChannel>>()
    private var shown = emptySet<Int>()

    val horizon: Instant get() = origin + GuideFutureHours.hours

    fun restart(now: Instant) {
        origin = originFor(now)
        pages.clear()
        shown = emptySet()
    }

    fun pagesFor(from: Instant, to: Instant): IntRange {
        val last = pageOf(horizon - 1.minutes)
        return pageOf(from).coerceIn(0, last)..pageOf(to).coerceIn(0, last)
    }

    suspend fun ensure(wanted: IntRange) {
        for (page in wanted) {
            while (page !in pages) {
                loading = true
                val from = origin + PageLength * page
                val loaded = try {
                    load(from, from + PageLength)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    loading = false
                    delay(RetryAfter)
                    continue
                }
                pages[page] = loaded
            }
            // Apart from the fetch: a scroll cancels this between the two, and the page is not fetched again.
            if (page !in shown) {
                val fetched = pages.toMap()
                rows = withContext(Dispatchers.Default) { mergePages(fetched.entries.sortedBy { it.key }.map { it.value }) }
                shown = fetched.keys
            }
            loading = false
        }
    }

    private fun pageOf(at: Instant): Int = ((at - origin) / PageLength).toInt()

    private companion object {
        fun originFor(now: Instant) = ticksBetween(now - Behind - 30.minutes, now, 30.minutes).first()
    }
}

/** Channels keep the order the first page gives them; a programme on both sides of a join is one. */
internal fun mergePages(pages: List<List<LiveGuideChannel>>): List<GuideRow> {
    val channels = LinkedHashMap<String, LiveGuideChannel>()
    for (row in pages.flatten()) {
        val known = channels[row.channel.id]
        channels[row.channel.id] = if (known == null) row else known.copy(entries = known.entries + row.entries)
    }
    return channels.values.map { row -> row.copy(entries = row.entries.distinctBy { it.id }).toRow() }
}
