package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AudioTrackDto
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvStreamDto
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveBuffer
import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.PlaybackSubtitleTrackDto
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.SessionChapter
import dev.kobbler.app.data.SkipSegment
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.livetv.GuideShow
import dev.kobbler.app.ui.dashboard.livetv.guideCells
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.FocusVisibility
import dev.kobbler.kobfocus.LocalFocusVisibility
import dev.kobbler.kobfocus.arrowsMoveFocus
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

internal enum class Scene(val live: Boolean = false) { Episode, Film, Recording, Tuner(live = true), Iptv(live = true) }

internal val SceneRoutes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
    "/api/v1/admin/iptv/channels/c20/sources" to { _ ->
        (1..6).joinToString(",", "[", "]") { """{"id":"s$it","provider_name":"Provider $it","name":"Channel 20 feed $it","quality":"1080p"}""" }
    },
    "/api/v1/admin/livetv/recordings/rec-1/ad-breaks" to { _ -> """{"items":[{"id":"b1","start_seconds":600.0,"end_seconds":780.0}]}""" },
)

internal val SceneShow = TvShow(
    id = "show-1", title = "Cape Fear", year = 2026, posterUrl = "",
    seasons = listOf(1, 2).map { s ->
        Season(number = s, id = "season-$s", episodes = (1..9).map { e -> Episode(id = "s${s}e$e", number = e, title = "Season $s part $e", synopsis = "What happens in part $e.", filePath = "/m/s${s}e$e.mkv") })
    },
)

private fun aired(channel: Int): List<GuideShow> {
    val now = Clock.System.now()
    return (0..3).map { i -> GuideShow("g$channel-$i", "Programme ${channel * 10 + i}", now + (45 * i - 12).minutes, now + (45 * i + 33).minutes) }
}

private fun tuner(n: Int) = LiveChannel(
    id = "c$n", name = "Channel $n", lcn = "$n", callsign = null, logoUrl = null, network = null, region = null, kind = null, hd = true,
    enabled = true, favourite = false, muxLabel = null, typeLabel = null, hasGuide = true, guideEntryCount = 4, videoCodec = null, audioCodec = null, signalQuality = null,
).forPlayer(guideCells(aired(n)))

private fun iptv(n: Int) = IptvChannel("c$n", "Channel $n", null, null, null, null).forPlayer(emptyList()).let { PlayerChannel(it.id, it.name, null, null, guideCells(aired(n)), iptv = it.iptv) }

/** One of everything the player can be playing, with every menu it has in use. */
internal fun sceneState(scene: Scene): GlobalPlayerState = GlobalPlayerState().apply {
    isFullscreen = true
    sessionId = "sess-1"
    serverAudioTracks = listOf("English", "French", "Commentary").mapIndexed { i, name -> AudioTrackDto(streamIndex = i + 1, codec = "aac", languageName = name, isDefault = i == 0) }
    selectedServerAudioIndex = 1
    serverSubtitleTracks = listOf("English", "English forced", "French", "German", "Spanish").mapIndexed { i, name -> PlaybackSubtitleTrackDto(trackId = "t$i", languageName = name, format = "vtt", url = "/subs/$i.vtt") }
    selectedServerSubtitleTrackId = "t0"
    when (scene) {
        Scene.Episode -> {
            mediaType = "episode"; mediaId = "s1e2"; title = "Cape Fear"; subtitle = "S1 E2 · Season 1 part 2"
            episodeShow = SceneShow
            onPlayEpisode = {}
            onSkipNext = {}
            onSkipPrevious = {}
            chapters = (0..7).map { SessionChapter(it, "Chapter name $it", it * 400.0, (it + 1) * 400.0) }
        }
        Scene.Film -> {
            mediaType = "movie"; mediaId = "m1"; title = "Dune: Part Two"; subtitle = "2024"
            chapters = (0..11).map { SessionChapter(it, null, it * 260.0, (it + 1) * 260.0) }
        }
        Scene.Recording -> { mediaType = "recording"; mediaId = "rec-1"; recordingId = "rec-1"; title = "Taskmaster"; subtitle = "Recorded from Channel 9" }
        Scene.Tuner, Scene.Iptv -> {
            val channel = if (scene == Scene.Tuner) ::tuner else ::iptv
            mediaType = if (scene == Scene.Tuner) "livetv" else "iptv"
            mediaId = "c20"; title = "Channel 20"; isLive = true
            serverSubtitleTracks = emptyList()
            val column = (1..40).map(channel)
            DataCache.put(if (scene == Scene.Tuner) "livetv-rail" else "iptv-rail", column)
            live.tuned(column[6])
            live.tuned(column[19])
            if (scene == Scene.Tuner) {
                liveSessionId = "live-1"
                livePlaylistUrl = "http://stub/playlist.m3u8"
                liveTimeshift = true
                liveBuffer = LiveBuffer(startTime = null, endTime = null, liveEdgeSeconds = 600.0, durationSeconds = 600.0, retainedSeconds = 600.0, capSeconds = 3600.0)
            } else {
                live.streamCount = 6
                live.archived = true
                live.stream = IptvStreamDto("s1", "Provider 1", "Channel 20 feed 1", "1080p")
            }
        }
    }
    if (!scene.live) {
        fileId = "file-1"
        isDebrid = scene != Scene.Recording
        onSwitchStream = {}
        skipSegments = if (scene == Scene.Recording) listOf(SkipSegment("ad_break", 600.0, 780.0))
        else listOf(SkipSegment("credits", 2_900.0, 3_240.0))
    }
}

internal fun scenePlayer(scene: Scene) = FakePlayer().apply {
    durationMs.value = if (scene.live) 600_000 else 3_240_000
    currentMs.value = if (scene.live) 600_000 else 1_100_000
    state.value = PlayerState.PLAYING
    isPlaying.value = true
    positionReported.value = true
}

@Composable
internal fun ScenePlayer(scene: Scene, state: GlobalPlayerState, url: String, formFactor: FormFactor, player: FakePlayer = scenePlayer(scene), onFinished: (() -> Unit)? = null, canWant: Boolean = true, onBack: () -> Unit = {}, surface: @Composable (Modifier) -> Unit = {}) {
    val focusSeen = remember { FocusVisibility(visible = formFactor != FormFactor.Phone) }
    KobappTheme(formFactor = formFactor) {
        CompositionLocalProvider(LocalFocusVisibility provides focusSeen) { FocusScopeHost(id = "test", store = FocusScopeStore()) {
            surface(Modifier.fillMaxSize())
            Box(Modifier.arrowsMoveFocus()) { FullscreenVideoPlayer(
                player = player, state = state, api = KobblerApi(HttpClient(), url, "token", canWant = canWant), formFactor = formFactor,
                onBack = onBack, onFinished = onFinished, isFullscreen = true, onToggleFullscreen = {}, videoSurface = {}, onOpenGuide = {},
            ) }
        } }
    }
}

/** Waits a frame at a time, so that a countdown on screen does not run out while something else is waited for. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.waitByFrames(until: () -> Boolean) {
    mainClock.autoAdvance = false
    val giveUp = TimeSource.Monotonic.markNow() + UiTimeoutMs.milliseconds
    while (!until()) {
        check(giveUp.hasNotPassedNow()) { "gave up waiting" }
        mainClock.advanceTimeByFrame()
        Thread.sleep(5)
    }
}
