package dev.kobbler.app.ui.dashboard.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TimeLeftTest {

    @Test
    fun `time left names both its units`() {
        val now = Instant.fromEpochSeconds(1_800_000_000)
        val cases = mapOf<Duration, String>(
            20.seconds to "1 min", 59.minutes to "59 min", 1.hours to "1 h", 3.hours + 3.minutes to "3 h 3 min", 2.hours + 59.minutes + 1.seconds to "3 h",
        )
        for ((left, label) in cases) assertEquals(label, timeUntil(now + left, now))
    }
}
