package dev.kobbler.app.ui.player

import dev.kobbler.app.ui.dashboard.livetv.GuideShow
import dev.kobbler.app.ui.dashboard.livetv.guideCells
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class LiveBarTest {
    private val now = Instant.parse("2026-12-24T20:30:00Z")
    private val minute = 60_000L

    private fun show(title: String, from: Int, to: Int) = GuideShow(title, title, now + from.minutes, now + to.minutes)

    /** Tuned in ten minutes ago, everything since is kept. */
    private val clock = LiveClock(edgeMs = 10 * minute, retainedMs = 10 * minute, at = now)

    @Test
    fun the_bar_spans_the_programme_and_only_what_was_received_can_be_reached() {
        val bar = liveBar(guideCells(listOf(show("Film", -30, 60))), clock, now, tunedAt = now - 10.minutes, rewindable = true)

        assertEquals(-20 * minute, bar.startMs)
        assertEquals(70 * minute, bar.endMs)
        assertEquals(0L, bar.seekableFromMs)
        assertEquals(10 * minute, bar.liveMs)
        assertEquals(1f / 3, bar.fraction(bar.liveMs), 0.001f)
    }

    @Test
    fun a_run_of_short_shows_is_one_bar_with_a_tick_at_each() {
        val bar = liveBar(guideCells(listOf(show("One", -5, 0), show("Two", 0, 6), show("Three", 6, 10))), clock, now, tunedAt = now - 10.minutes, rewindable = true)

        assertEquals(5 * minute, bar.startMs)
        assertEquals(20 * minute, bar.endMs)
        assertEquals(listOf(10 * minute, 16 * minute), bar.ticks)
        assertEquals(5 * minute, bar.seekableFromMs)
    }

    @Test
    fun with_nothing_listed_it_runs_from_the_tune_to_now() {
        val bar = liveBar(emptyList(), clock, now, tunedAt = now - 10.minutes, rewindable = true)

        assertEquals(0L, bar.startMs)
        assertEquals(10 * minute, bar.endMs)
        assertEquals("Now", bar.endLabel)
    }

    @Test
    fun a_programme_that_has_ended_is_live_to_its_end() {
        val watching = now - 8.minutes
        val bar = liveBar(guideCells(listOf(show("Over", -40, -5), show("Next", -5, 60))), clock, watching, tunedAt = now - 10.minutes, rewindable = true)

        assertEquals(5 * minute, bar.endMs)
        assertEquals(bar.endMs, bar.liveMs)
    }

    @Test
    fun a_buffer_that_dropped_its_start_is_reachable_from_what_is_left() {
        val trimmed = LiveClock(edgeMs = 200 * minute, retainedMs = 180 * minute, at = now)
        val bar = liveBar(guideCells(listOf(show("Long", -300, 60))), trimmed, now, tunedAt = now - 200.minutes, rewindable = true)

        assertEquals(20 * minute, bar.seekableFromMs)
    }

    @Test
    fun a_little_behind_is_still_live() {
        assertNull(behindLabel(5))
        assertEquals("45 sec", behindLabel(47))
        assertEquals("5 min", behindLabel(290))
        assertEquals("1 h 5 min", behindLabel(3_900))
    }
}
