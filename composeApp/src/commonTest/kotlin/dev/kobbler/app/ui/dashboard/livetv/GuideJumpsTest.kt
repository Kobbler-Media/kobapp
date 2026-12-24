package dev.kobbler.app.ui.dashboard.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class GuideJumpsTest {

    private fun jumps(now: String) = guideJumps(Instant.parse(now), TimeZone.UTC).map { (label, at) -> label to at?.toString() }

    @Test
    fun `the afternoon offers tonight, late and the morning`() = assertEquals(
        listOf("Now" to null, "Tonight" to "2026-12-24T19:30:00Z", "Late" to "2026-12-24T23:00:00Z", "Morning" to "2026-12-25T07:00:00Z"),
        jumps("2026-12-24T14:10:00Z"),
    )

    @Test
    fun `times already here or gone are left out`() {
        assertEquals(listOf("Now", "Late", "Morning"), jumps("2026-12-24T20:42:00Z").map { it.first })
        assertEquals(listOf("Now" to null, "Morning" to "2026-12-25T07:00:00Z"), jumps("2026-12-24T22:30:00Z"))
        assertEquals("2026-12-25T07:00:00Z", jumps("2026-12-25T03:00:00Z").last().second)
    }
}
