package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.PositionResponse
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobplayer.ui.PlayerChrome
import kotlinx.coroutines.delay

/*
 * The server counts a title watched at 90% even when the ending has not started yet, so a
 * viewer who stopped there and comes back is opened at the top. Offer the place they left,
 * and take it unless they say otherwise.
 */

const val RESUME_OFFER_SECONDS = 5

/** Only a play that opened at the top was denied a resume. */
const val RESUME_OFFER_START_WINDOW_MS = 30_000L

/** With no credits marked, where they are taken to start: the server calls a title watched from here on too. */
private const val UNMARKED_ENDING = 0.9

fun earlyFinishSeconds(state: PositionResponse, segments: List<SkipSegment>, durationSeconds: Double): Int? {
    if (!state.watched) return null
    val position = state.positionSeconds?.takeIf { it > RESUME_MIN_SECONDS } ?: return null
    val ending = segments.filter { it.segmentType == "credits" }.minOfOrNull { it.startSeconds }
        ?: (durationSeconds * UNMARKED_ENDING)
    return position.takeIf { it < ending }
}

suspend fun GlobalPlayerState.considerResumeOffer(api: KobblerApi, durationMs: Long) {
    val type = mediaType?.takeIf { it == "movie" || it == "episode" } ?: return
    val id = mediaId?.takeIf { it != startedOver } ?: return
    val state = api.getWatchState(type, id) ?: return
    if (id != mediaId) return
    resumeOfferHeld = false
    resumeOffer = earlyFinishSeconds(state, skipSegments, durationMs / 1000.0)
}

fun GlobalPlayerState.acceptResumeOffer(seekToMs: (Long) -> Unit) {
    val at = resumeOffer ?: return
    resumeOffer = null
    seekToMs(at * 1000L)
}

fun GlobalPlayerState.dismissResumeOffer() {
    resumeOffer = null
}

/** Resumes by itself, unless the viewer has reached for the offer or the controls: then it only waits, and goes away unanswered. */
suspend fun GlobalPlayerState.runResumeOffer(seekToMs: (Long) -> Unit) {
    if (resumeOfferHeld) {
        delay(PromptFadesAfterMs)
        return dismissResumeOffer()
    }
    for (left in RESUME_OFFER_SECONDS downTo 1) {
        resumeOfferCountdown = left
        delay(1000)
    }
    resumeOfferCountdown = null
    acceptResumeOffer(seekToMs)
}

/** A stream's credits can be found after the offer was made. */
fun GlobalPlayerState.withdrawOfferInCredits() {
    val at = resumeOffer ?: return
    if (skipSegments.any { it.segmentType == "credits" && at >= it.startSeconds }) dismissResumeOffer()
}

@Composable
internal fun ResumeOfferCard(
    atSeconds: Int,
    countdown: Int?,
    chrome: PlayerChrome,
    thumbnail: (@Composable () -> Unit)?,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onChoosing: () -> Unit,
    resumeModifier: Modifier,
) {
    val at = playbackClock(atSeconds)
    PromptCard("Pick up where you left off", "Stopped at $at", null, chrome, onChoosing = onChoosing, picture = thumbnail) {
        PromptAnswer(if (countdown != null) "Resume from $at ($countdown)" else "Resume from $at", main = true, onResume, resumeModifier.focusKey("ctrl.resumeoffer.resume"), widest = countdown?.let { "Resume from $at (0)" })
        PromptAnswer("Cancel", main = false, onCancel, Modifier.focusKey("ctrl.resumeoffer.cancel"))
    }
}
