package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.PositionResponse
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobplayer.ui.PlayerChrome

/*
 * The server counts a title watched at 90% even when the ending has not started yet, so a
 * viewer who stopped there and comes back is opened at the top. Offer the place they left,
 * and take it unless they say otherwise.
 */

const val RESUME_OFFER_SECONDS = 5

/** Only a play that opened at the top was denied a resume. */
const val RESUME_OFFER_START_WINDOW_MS = 30_000L

/** With no credits to go by, a position this near the end is the end. */
private const val END_MARGIN_SECONDS = 15

fun earlyFinishSeconds(state: PositionResponse, segments: List<SkipSegment>, durationSeconds: Double): Int? {
    if (!state.watched) return null
    val position = state.positionSeconds?.takeIf { it > RESUME_MIN_SECONDS } ?: return null
    val ending = segments.filter { it.segmentType == "credits" }.minOfOrNull { it.startSeconds }
        ?: (durationSeconds - END_MARGIN_SECONDS)
    return position.takeIf { it < ending }
}

suspend fun GlobalPlayerState.considerResumeOffer(api: KobblerApi, durationMs: Long) {
    val type = mediaType?.takeIf { it == "movie" || it == "episode" } ?: return
    val id = mediaId ?: return
    val state = api.getWatchState(type, id) ?: return
    if (id != mediaId) return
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

@Composable
internal fun ResumeOfferCard(
    atSeconds: Int,
    countdown: Int?,
    chrome: PlayerChrome,
    thumbnail: (@Composable () -> Unit)?,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    resumeModifier: Modifier,
) {
    val at = playbackClock(atSeconds)
    PromptCard("Pick up where you left off", "Stopped at $at", null, chrome, picture = thumbnail) {
        PromptAnswer(if (countdown != null) "Resume from $at ($countdown)" else "Resume from $at", main = true, onResume, resumeModifier.focusKey("ctrl.resumeoffer.resume"), widest = countdown?.let { "Resume from $at (0)" })
        PromptAnswer("Cancel", main = false, onCancel, Modifier.focusKey("ctrl.resumeoffer.cancel"))
    }
}
