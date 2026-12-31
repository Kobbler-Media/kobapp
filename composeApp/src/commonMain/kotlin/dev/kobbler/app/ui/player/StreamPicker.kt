package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.StreamOption
import dev.kobbler.app.data.StreamSearchResult
import dev.kobbler.app.ui.detail.StreamOptionsOverlay
import dev.kobbler.app.ui.detail.StreamReport
import dev.kobbler.app.ui.detail.withReport
import dev.kobbler.app.ui.navigation.BackInterceptors
import dev.kobbler.app.ui.navigation.LocalBackInterceptors
import dev.kobbler.app.ui.navigation.backInput
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobplayer.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class StreamPicker internal constructor(val onSelect: (StreamOption) -> Unit) {
    var result by mutableStateOf<StreamSearchResult?>(null)
        internal set
}

/** What a picked release is played as while it resolves: the player opens on it at once. */
class PickedRelease(
    val id: String,
    val title: String,
    val subtitle: String?,
    val posterUrl: String?,
)

/**
 * The picker is drawn over everything, the player included: opened from the player's own
 * controls, one drawn by the detail screen underneath stayed out of sight until the player
 * closed.
 */
fun GlobalPlayerState.pickStream(
    scope: CoroutineScope,
    player: Player?,
    release: PickedRelease,
    search: suspend () -> StreamSearchResult,
    play: suspend (StreamOption) -> Unit,
) {
    val chooseAgain = { pickStream(scope, player, release, search, play) }
    val picker = StreamPicker { option ->
        streamPicker = null
        var playing: Job? = null
        val cancelSwitch = if (mediaId != null && player != null) {
            beginSwitching(player, release) { playing?.cancel() }.also { onChooseRelease = chooseAgain }
        } else {
            beginPreparing(
                id = release.id,
                newTitle = release.title,
                newSubtitle = release.subtitle,
                newPosterUrl = release.posterUrl,
                onCancel = {
                    playing?.cancel()
                    cancelPreparing()
                },
                onChooseRelease = chooseAgain,
            )
            null
        }
        playing = scope.launch {
            play(option)
            lowerIdleShell()
            if (cancelSwitch != null && onPreparingCancel === cancelSwitch) {
                if (isPreparing) cancelSwitch() else onPreparingCancel = null
            }
        }
    }
    streamPicker = picker
    scope.launch {
        picker.result = runCatching { search() }
            .getOrElse { StreamSearchResult(emptyList(), listOf("Search failed")) }
    }
}

@Composable
fun StreamPickerHost(gps: GlobalPlayerState, api: KobblerApi) {
    val picker = gps.streamPicker ?: return
    // Warming finishes after the search returns, so an option listed as unknown can become
    // verified-instant while the picker is open.
    LaunchedEffect(picker) {
        api.libraryEvents().collect { frame -> picker.result = applyWarmReady(picker.result, frame) }
    }
    val dismiss = { gps.streamPicker = null }
    val backs = remember { BackInterceptors() }
    // Drawn outside the scaffold, whose key handler is what carries a remote's Back to
    // InterceptBack, so the press is carried from here.
    CompositionLocalProvider(LocalBackInterceptors provides backs) { FocusScopeHost(id = "stream-picker") {
        Box(Modifier.backInput { backs.consume() }) {
            StreamOptionsOverlay(
                options = picker.result?.options.orEmpty(),
                errors = picker.result?.errors.orEmpty(),
                loading = picker.result == null,
                onSelect = picker.onSelect,
                onDismiss = dismiss,
                playing = gps.debridPlayback?.playing?.takeIf { gps.isDebrid },
                title = gps.title.takeIf { gps.isFullscreen && it.isNotBlank() },
                subtitle = gps.subtitle,
                onReports = { marks -> gps.teardownScope.launch { gps.sendReports(api, null, marks) } },
            )
        }
    } }
}

internal suspend fun GlobalPlayerState.sendReports(api: KobblerApi, found: StreamSearchResult?, marks: List<StreamReport>): StreamSearchResult? {
    var result = found
    for (mark in marks) {
        try {
            api.reportBadCopy(mark.option, mark.bad)
            result = result?.withReport(mark.option, mark.bad)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            flashNote("Couldn't save that report")
        }
    }
    return result
}

/** A switch of the release already playing picks up at the playhead, not the last save. */
internal fun GlobalPlayerState.switchFromSec(player: Player?, id: String): Int? =
    player?.takeIf { mediaId == id }?.let { (timeline.toAbsoluteMs(it.currentMs.value) / 1000).toInt() }
