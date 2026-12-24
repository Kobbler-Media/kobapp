package dev.kobbler.app.ui.player

import dev.kobbler.app.data.IptvStreamDto
import kotlin.test.Test
import kotlin.test.assertEquals

class StreamLabelsTest {

    private fun stream(quality: String?) = IptvStreamDto("s1", providerName = "Trex", quality = quality, healthScore = 100)

    @Test
    fun `qualities read as they are written, and an unknown one is left out`() {
        val cases = mapOf("hd" to "HD", "fhd" to "FHD", "uhd" to "UHD", "SD" to "SD", "4k" to "4K", "720p" to "720p", "1080P" to "1080p", "1080i" to "1080i", "unknown" to null, "Unknown" to null, " " to null, null to null)
        for ((quality, shown) in cases) assertEquals(shown, stream(quality).qualityLabel, "$quality")
        assertEquals("Playing now · HD · Health 100 of 100 · Trex", streamFacts(stream("hd"), playing = true))
        assertEquals("Health 100 of 100 · Trex", streamFacts(stream("unknown"), playing = false))
    }

    @Test
    fun `the menu says what is playing the same way`() {
        fun line(quality: String) = playingLine(GlobalPlayerState().apply { live.stream = stream(quality) })
        assertEquals("FHD, Trex", line("fhd"))
        assertEquals("Trex", line("unknown"))
    }
}
