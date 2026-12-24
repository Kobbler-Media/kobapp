package dev.kobbler.app.ui.dashboard.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

class GuideFavsTest {

    private val now = T0 + 30.minutes

    private fun fav(title: String, from: Int, to: Int?, channel: String = "c", followed: Boolean = true) = GuideFav(
        show = show(title, from, to ?: (from + 60)), channelId = channel, channelName = channel, channelLogo = null, followed = followed,
    )

    private fun titles(followed: List<GuideFav>, learned: List<GuideFav>) = pickFavs(followed, learned, now).map { it.show.title }

    @Test
    fun `followed shows lead, on now first and then soonest`() {
        assertEquals(
            listOf("On B", "On A", "Soon", "Later"),
            titles(listOf(fav("Later", 200, 260), fav("On A", 20, 60), fav("Soon", 40, 60), fav("Over", 0, 30), fav("On B", 0, 60)), emptyList()),
        )
    }

    @Test
    fun `learned suggestions only fill the row out`() {
        val learned = (1..8).map { fav("Learned $it", 0, 60, channel = "l$it", followed = false) }
        assertEquals(listOf("Mine", "Learned 1", "Learned 2", "Learned 3"), titles(listOf(fav("Mine", 0, 60)), learned))
        val plenty = (1..5).map { fav("Mine $it", it, 60) }
        assertEquals(5, titles(plenty, learned).size, "enough followed shows leave no room for guesses")
        assertEquals(listOf("Learned 1", "Learned 2", "Learned 3", "Learned 4"), titles(emptyList(), learned))
    }

    @Test
    fun `a suggestion that is already followed is not offered twice`() {
        assertEquals(listOf("The Block"), titles(listOf(fav("The Block", 0, 60)), listOf(fav("THE BLOCK!", 0, 60, followed = false))))
    }

    @Test
    fun `two follows that find the same airing give one card`() {
        assertEquals(listOf("Bluey"), titles(listOf(fav("Bluey", 0, 60), fav("Bluey", 0, 60)), emptyList()))
    }
}
