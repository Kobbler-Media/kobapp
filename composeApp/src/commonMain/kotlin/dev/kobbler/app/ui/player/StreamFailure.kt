package dev.kobbler.app.ui.player

import dev.kobbler.app.data.ApiException

/**
 * One or two plain sentences for a stream that would not play. The error panel keeps the
 * full diagnostic behind a details toggle; this is what the viewer reads first.
 */
internal fun streamFailureSummary(cause: Throwable?, tried: Int, lostMidway: Boolean = false, source: String? = null): String {
    val what = when {
        lostMidway -> "The stream stopped and couldn't be picked up again."
        tried == 0 -> "No streams were found for this."
        tried == 1 -> "That stream wouldn't play."
        else -> "None of the $tried streams we tried would play."
    }
    val why = (cause as? ApiException)?.let { e ->
        (if (source == "usenet") usenetReasonSentence(e) else null) ?: reasonSentence(e)
    }
    return if (why == null) what else "$what $why"
}

private fun usenetReasonSentence(e: ApiException): String? = when (e.reason) {
    "not_cached" -> "Parts of the release are gone from your usenet providers."
    "unavailable" -> "None of your usenet providers could serve it right now."
    "timeout" -> "Your usenet providers took too long to answer."
    else -> null
}

/** For any failure without a summary of its own; [serverReason] is the stream's X-Kobbler-Error. */
internal fun playbackFailureSummary(cause: Throwable?, serverReason: String? = null): String {
    val why = serverReason?.takeIf { it.isNotBlank() } ?: (cause as? ApiException)?.let(::reasonSentence)
    return why ?: "The player couldn't open the stream."
}

// A 5xx body is whatever the server failed with — internal text, ids, paths. Only a refusal
// (4xx) is worded for the person who asked; past that only the header's fixed sentences are.
private fun ApiException.viewerSentence(alsoWorded: Int? = null): String? =
    viewerReason?.takeIf { it.isNotBlank() }
        ?: serverMessage?.takeIf { it.isNotBlank() && (statusCode in 400..499 || statusCode == alsoWorded) }

private fun reasonSentence(e: ApiException): String? = when (e.reason) {
    "blocked" -> "Your debrid service refused the release."
    "rate_limited" -> "Your debrid service is limiting requests right now — wait a minute and try again."
    "auth_failed" -> "Your debrid service rejected its API key. Check it in settings."
    "timeout" -> "Your debrid service took too long to answer."
    "not_video" -> "The release isn't a playable video."
    "not_cached" -> "The release isn't cached by your debrid service yet."
    "unavailable" -> "Your debrid service couldn't be reached."
    else -> e.viewerSentence() ?: "The server ran into a problem.".takeIf { e.statusCode >= 500 }
}

// The live routes answer a failed tune with 502 and a sentence written for the viewer.
private const val TuneFailedStatus = 502

internal fun liveFailureSummary(channel: String, cause: Throwable?, serverReason: String? = null): String {
    val what = "Couldn't tune ${channel.ifBlank { "this channel" }}."
    val why = (cause as? ApiException)?.viewerSentence(alsoWorded = TuneFailedStatus)
        ?: serverReason?.takeIf { it.isNotBlank() }
        ?: "The tuner may not have a strong enough signal on it right now. Try again, or pick another channel."
    return "$what $why"
}
