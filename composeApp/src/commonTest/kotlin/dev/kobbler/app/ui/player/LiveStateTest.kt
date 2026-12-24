package dev.kobbler.app.ui.player

import dev.kobbler.app.ui.dashboard.livetv.guideCells
import dev.kobbler.app.ui.dashboard.livetv.show
import kotlin.test.Test
import kotlin.test.assertEquals

class LiveStateTest {
    private val film = guideCells(listOf(show("Hugo", from = -60, to = 60)))
    private fun channel(id: String) = PlayerChannel(id = id, name = id, number = null, logoUrl = null, cells = emptyList())

    @Test
    fun listingsThatArriveBeforeTheFirstPictureAreKept() {
        val live = LiveState()
        live.opening(channel("a"), streams = 1)
        live.scheduled("a", film)
        live.tuned(channel("a"))
        assertEquals(film, live.schedule)
    }

    @Test
    fun listingsOfAChannelNotTunedYetWait() {
        val live = LiveState()
        live.tuned(channel("a"))
        live.scheduled("a", film)
        live.opening(channel("b"), streams = 1)
        live.scheduled("b", emptyList())
        assertEquals(film, live.schedule)
        live.tuned(channel("b"))
        assertEquals(emptyList(), live.schedule)
    }
}
