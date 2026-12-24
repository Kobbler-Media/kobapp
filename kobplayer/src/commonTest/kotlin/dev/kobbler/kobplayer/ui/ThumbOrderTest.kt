package dev.kobbler.kobplayer.ui

import dev.kobbler.kobplayer.TrackInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class ThumbOrderTest {
    private val tracks = listOf("a", "b", "c", "d").map { TrackInfo(it, it) }

    private fun order(inUse: String?) = fromThumbUp(tracks, inUse).map { it.id }

    @Test
    fun theTrackInUseIsLowestThenTheFirstOnes() {
        assertEquals(listOf("c", "d", "b", "a"), order(null))
        assertEquals(listOf("c", "d", "b", "a"), order("a"))
        assertEquals(listOf("d", "b", "a", "c"), order("c"))
    }

    @Test
    fun nothingIsLostFromAShortList() {
        assertEquals(listOf("a"), fromThumbUp(tracks.take(1), "a").map { it.id })
        assertEquals(emptyList(), fromThumbUp(emptyList(), "a"))
    }
}
