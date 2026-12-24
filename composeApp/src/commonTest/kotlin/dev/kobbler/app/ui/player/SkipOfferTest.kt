package dev.kobbler.app.ui.player

import dev.kobbler.app.data.SkipSegment
import dev.kobbler.app.ui.dashboard.livetv.minutesLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class SkipOfferTest {
    private val length = 3_000_000L
    private fun part(type: String, from: Int, to: Int) = SkipSegment(type, from.toDouble(), to.toDouble())
    private val credits = part("credits", 2_800, 3_000)
    private val first = part("credits", 2_500, 2_600)
    private val scene = part("post_credits_scene", 2_950, 2_990)

    private fun offer(on: SkipSegment?, all: List<SkipSegment> = listOfNotNull(on), film: Boolean = false, next: Boolean = false, ads: String = "button") =
        offerFor(on, all, length, film, next, ads)

    @Test
    fun creditsGoToTheFootageAfterThemAndNowhereWhenTheyRunOut() {
        assertNull(creditsSkipTarget(credits, listOf(credits), length))
        assertEquals(2_600_000, creditsSkipTarget(first, listOf(first, credits), length))
        assertEquals(2_950_000, creditsSkipTarget(credits.copy(endSeconds = 2_940.0), listOf(credits.copy(endSeconds = 2_940.0), scene), length))
        assertEquals(2_600_000, creditsSkipTarget(first, listOf(first), length))
    }

    @Test
    fun whatIsOfferedDependsOnWhatIsPlaying() {
        assertNull(offer(null))
        assertNull(offer(scene))
        assertEquals(Offer.Next(credits.key, atEnd = false), offer(credits, next = true))
        assertEquals("Skip Credits", assertIs<Offer.Skip>(offer(credits)).label)
        assertEquals("Finish film", assertIs<Offer.Skip>(offer(credits, film = true)).label)
        val before = credits.copy(endSeconds = 2_940.0)
        for (next in listOf(true, false)) assertEquals("Skip to extra scene", assertIs<Offer.Skip>(offer(before, listOf(before, scene), film = !next, next = next)).label)
    }

    @Test
    fun adsAreOfferedWithTheirLengthUnlessTheServerOnlyMarksThem() {
        val ads = part("ad_break", 600, 840)
        val shown = assertIs<Offer.Skip>(offer(ads))
        assertEquals(840_000L, shown.toMs)
        assertEquals(minutesLabel(240), shown.length)
        assertNull(offer(ads, ads = "shade"))
        assertIs<Offer.Skip>(offer(ads, ads = "auto"))
    }
}
