package dev.kobbler.app.ui.dashboard.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone

class GuideTimelineTest {

    private val scale = GuideScale(T0, perHour = 360f)
    private val cells = guideCells(listOf(show("A", 0, 60), show("B", 60, 90), show("C", 120, 180), show("D", 180, 300)))

    @Test
    fun `time and distance convert both ways`() {
        assertEquals(540f, scale.x(T0 + 90.minutes))
        assertEquals(T0 + 90.minutes, scale.time(540f))
        assertEquals(-180f, scale.x(T0 - 30.minutes))
    }

    @Test
    fun `only cells touching the window are kept`() {
        fun view(from: Int, to: Int) = cellsBetween(cells, T0 + from.minutes, T0 + to.minutes).map { cells[it].title }
        assertEquals(listOf("A", "B"), view(30, 100))
        assertEquals(listOf("B"), view(60, 90))
        assertEquals(emptyList(), view(95, 115))
        assertEquals(listOf("D"), view(250, 900))
        assertEquals(emptyList(), view(300, 900))
        assertEquals(emptyList(), view(-100, 0))
    }

    @Test
    fun `half hours fall on local clock times`() {
        val from = Instant.parse("2026-12-24T09:10:00Z")
        assertEquals(
            listOf("2026-12-24T09:30:00Z", "2026-12-24T10:00:00Z").map(Instant::parse),
            ticksBetween(from, from + 1.hours, 30.minutes, TimeZone.UTC),
        )
        // Nepal is 5:45 ahead, so its half hours are quarter past and quarter to in UTC.
        assertEquals(
            listOf("2026-12-24T09:15:00Z", "2026-12-24T09:45:00Z").map(Instant::parse),
            ticksBetween(from, from + 1.hours, 30.minutes, UtcOffset(hours = 5, minutes = 45).asTimeZone()),
        )
    }

    @Test
    fun `the ruler snaps to now and names the part of the day`() {
        val utc = TimeZone.UTC
        val now = Instant.parse("2026-12-24T20:42:00Z")
        assertNull(rulerTime(now + 5.minutes, now))
        assertEquals(now + 9.minutes, rulerTime(now + 9.minutes, now))
        fun part(at: String) = dayPart(Instant.parse(at), now, utc)
        assertEquals("Tonight", part("2026-12-24T21:00:00Z"))
        assertEquals("This afternoon", part("2026-12-24T13:00:00Z"))
        assertEquals("Overnight", part("2026-12-25T02:00:00Z"))
        assertEquals("Tomorrow morning", part("2026-12-25T07:20:00Z"))
        assertEquals("Tomorrow night", part("2026-12-25T19:00:00Z"))
        assertEquals("Saturday morning", part("2026-12-26T09:00:00Z"))
    }

    @Test
    fun `right walks forward and left walks back to what is on`() {
        val now = T0 + 30.minutes
        var at: Instant? = null
        fun title() = cells[cellIndexAt(cells, at ?: now)].title
        val seen = mutableListOf(title())
        while (true) {
            at = stepCursor(cells, at, now, forward = true)?.time ?: break
            seen += title()
        }
        assertEquals(listOf("A", "B", "C", "D"), seen)
        repeat(3) { at = stepCursor(cells, at, now, forward = false)!!.time }
        assertNull(at, "walking back to what is on returns to following the clock")
        assertNull(stepCursor(cells, at, now, forward = false), "left of what is on leaves the grid")
    }

    @Test
    fun `moving between channels keeps the time`() {
        val other = guideCells(listOf(show("X", 0, 100), show("Y", 150, 200)))
        assertEquals("X", other[cellIndexAt(other, T0 + 60.minutes)].title)
        assertEquals("Y", other[cellIndexAt(other, T0 + 120.minutes)].title, "in a gap, what comes next")
        assertEquals("Y", other[cellIndexAt(other, T0 + 600.minutes)].title, "past the listings, the last one")
        assertEquals(-1, cellIndexAt(emptyList(), T0))
    }

    @Test
    fun `a time the clock has passed is now`() {
        val now = T0 + 130.minutes
        assertNull(liveCursor(T0 + 120.minutes, now))
        assertEquals(T0 + 180.minutes, liveCursor(T0 + 180.minutes, now))
    }

    @Test
    fun `a channel with nothing listed has nowhere to step`() {
        assertNull(stepCursor(emptyList(), null, T0, forward = true))
        assertNull(stepCursor(emptyList(), null, T0, forward = false))
    }
}
