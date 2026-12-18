package dev.kobbler.app.ui.player

import dev.kobbler.app.data.ApiException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class StreamFailureTest {
    private fun refused(reason: String) = ApiException(502, "Bad Gateway", "server text", reason)

    @Test
    fun usenetFailuresNameTheUsenetProvidersNotADebridService() {
        val cases = listOf(
            "not_cached" to "That stream wouldn't play. Parts of the release are gone from your usenet providers.",
            "unavailable" to "That stream wouldn't play. None of your usenet providers could serve it right now.",
            "timeout" to "That stream wouldn't play. Your usenet providers took too long to answer.",
            "not_video" to "That stream wouldn't play. The release isn't a playable video.",
        )
        for ((reason, expected) in cases) {
            assertEquals(expected, streamFailureSummary(refused(reason), tried = 1, source = "usenet"), reason)
        }
    }

    @Test
    fun aServerErrorReadsInPlainWordsNotTheServersText() {
        val internal = "all sources exhausted for channel 6b1f0c2e-uuid"
        for (status in listOf(500, 502, 503)) {
            val cause = ApiException(status, "Server Error", internal)
            assertEquals("That stream wouldn't play. The server ran into a problem.", streamFailureSummary(cause, tried = 1), "$status")
            assertEquals("The server ran into a problem.", playbackFailureSummary(cause), "$status")
        }
    }

    @Test
    fun aRefusalIsExplainedInTheServersOwnWords() {
        val cause = ApiException(404, "Not Found", "That episode has no file yet.")
        assertEquals("That stream wouldn't play. That episode has no file yet.", streamFailureSummary(cause, tried = 1))
        assertEquals("That episode has no file yet.", playbackFailureSummary(cause))
    }

    @Test
    fun theStreamsFailureReasonIsWhatTheViewerReads() {
        val stalled = "Playback stalled. Try again, or check the file for damage."
        val cause = ApiException(500, "Internal Server Error", "transcode_stalled", viewerReason = stalled)
        assertEquals("That stream wouldn't play. $stalled", streamFailureSummary(cause, tried = 1))
        assertEquals(stalled, playbackFailureSummary(cause))
        assertEquals(
            stalled,
            playbackFailureSummary(RuntimeException("VLC playback error"), serverReason = stalled),
        )
        assertFalse("VLC" in playbackFailureSummary(RuntimeException("VLC playback error")))
    }

    @Test
    fun debridFailuresKeepTheirCopy() {
        assertEquals(
            "That stream wouldn't play. The release isn't cached by your debrid service yet.",
            streamFailureSummary(refused("not_cached"), tried = 1, source = "torrent"),
        )
        assertEquals(
            "That stream wouldn't play. Your debrid service couldn't be reached.",
            streamFailureSummary(refused("unavailable"), tried = 1, source = null),
        )
    }
}
