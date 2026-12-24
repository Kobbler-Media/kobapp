package dev.kobbler.app.ui.dashboard.livetv

import dev.kobbler.app.data.LiveGuideChannel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class GuideFeedTest {

    @Test
    fun `a programme on both sides of a join is one, and channels keep their order`() {
        val film = entry("film", "Film", 300, 420)
        val rows = mergePages(
            listOf(
                listOf(LiveGuideChannel(channel("b"), listOf(entry("news", "News", 0, 300), film)), LiveGuideChannel(channel("a"), emptyList())),
                listOf(LiveGuideChannel(channel("a"), listOf(entry("late", "Late", 400, 460))), LiveGuideChannel(channel("b"), listOf(film, entry("shop", "Shop", 420, 480)))),
            ),
        )
        assertEquals(listOf("b", "a"), rows.map { it.channel.id })
        assertEquals(listOf("News", "Film", "Shop"), rows[0].cells.map { it.title })
    }

    @Test
    fun `each page is asked for once, and again after a restart`() = runTest {
        val asked = mutableListOf<Instant>()
        val feed = GuideFeed(T0) { from, _ -> asked += from; emptyList() }
        feed.ensure(feed.pagesFor(T0, T0 + 3.hours))
        feed.ensure(feed.pagesFor(T0 + 1.hours, T0 + 7.hours))
        assertEquals(listOf(feed.origin, feed.origin + 6.hours), asked)
        feed.restart(T0 + 5.hours)
        feed.ensure(feed.pagesFor(T0 + 5.hours, T0 + 6.hours))
        assertEquals(3, asked.size)
    }

    @Test
    fun `nothing is asked for beyond the horizon`() {
        val feed = GuideFeed(T0) { _, _ -> emptyList() }
        assertEquals(feed.pagesFor(feed.horizon - 1.minutes, feed.horizon).last, feed.pagesFor(feed.horizon, feed.horizon + 90.hours).last)
    }

    @Test
    fun `the guide opens on the channel watched last when it has listings`() {
        fun row(id: String, listed: Boolean = true) = GuideRow(channel(id), if (listed) guideCells(listOf(show("On $id", 0, 60))) else emptyList())
        val rows = listOf(row("a"), row("b"), row("c", listed = false))
        val opened = listOf("b", "gone", null, "c").associateWith { entryRow(rows, it)?.channel?.id }
        assertEquals(mapOf("b" to "b", "gone" to "a", null to "a", "c" to "a"), opened)
        assertEquals("c", entryRow(listOf(row("c", listed = false)), "b")?.channel?.id, "a lineup with no guide can still be watched")
        assertEquals(null, entryRow(emptyList(), "b"))
    }


    @Test
    fun `a page that arrived as the viewer scrolled on is still shown`() = runTest {
        var asking: Job? = null
        val feed = GuideFeed(T0) { _, _ ->
            asking?.cancel()
            listOf(LiveGuideChannel(channel("a"), listOf(entry("news", "News", 0, 60))))
        }
        asking = launch { feed.ensure(0..0) }
        asking.join()
        asking = null
        feed.ensure(0..0)
        assertEquals(listOf("News"), feed.rows.single().cells.map { it.title })
    }
}
