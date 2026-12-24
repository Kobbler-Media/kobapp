package dev.kobbler.app.ui.dashboard.iptv

import dev.kobbler.app.data.IptvEvent
import dev.kobbler.app.data.IptvSource
import dev.kobbler.app.data.LiveFollowAiring
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IptvFollowingTest {

    private fun event(title: String, vararg sides: String, channel: String) = IptvEvent(
        key = title, title = title, sides = sides.toList(), competition = "NBA", startsAt = "2026-12-24T00:30:00Z",
        live = false, channels = listOf(IptvSource(channel, channel)),
    )

    private fun airing(source: String, title: String, channel: String) = LiveFollowAiring(
        followId = "f", source = source, title = title, subtitle = null, synopsis = null, sides = emptyList(), startTime = "2026-12-25T09:00:00Z", endTime = null, live = true,
        imageUrl = null, tint = null, channelId = channel, channelName = channel, channelLogo = null, channels = emptyList(), entryId = null,
    )

    private val followed = setOf("New York Knicks", "City of Palms Classic")

    @Test
    fun `a match is followed by either side and a one-off by its name`() {
        val events = listOf(
            event("Knicks at Jazz", "Utah Jazz", "New York Knicks", channel = "1"),
            event("City of Palms Classic", channel = "2"),
            event("Magic at Hornets", "Orlando Magic", "Charlotte Hornets", channel = "3"),
        )
        assertEquals(listOf("1", "2"), iptvFollowing(events, emptyList(), followed::contains).events.map { it.channels.single().id })
    }

    @Test
    fun `an airing already shown as a match, or on the antenna, is not repeated`() {
        val events = listOf(event("Knicks at Jazz", "Utah Jazz", "New York Knicks", channel = "1"))
        val airings = listOf(
            airing(LiveFollowAiring.Event, "Knicks at Jazz", "1"),
            airing(LiveFollowAiring.Event, "Knicks at Heat", "9"),
            airing(LiveFollowAiring.AlwaysOn, "Seinfeld", "4"),
            airing(LiveFollowAiring.Tuner, "Gruen", "5"),
        )
        val following = iptvFollowing(events, airings, followed::contains)
        assertEquals(listOf("Knicks at Jazz", "Knicks at Heat"), following.events.map { it.title })
        assertEquals(listOf("Seinfeld"), following.airings.map { it.title })
        assertTrue(iptvFollowing(emptyList(), emptyList(), followed::contains).isEmpty)
    }


    @Test
    fun `two follows that find the same thing give one card`() {
        val twice = listOf(airing(LiveFollowAiring.AlwaysOn, "NCIS", "4"), airing(LiveFollowAiring.AlwaysOn, "NCIS", "4"))
        assertEquals(1, iptvFollowing(emptyList(), twice, followed::contains).airings.size)
    }
}
