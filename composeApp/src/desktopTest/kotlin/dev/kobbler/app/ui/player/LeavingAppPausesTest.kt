package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobplayer.PlayerState
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LeavingAppPausesTest {

    private val app = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private data class Case(
        val name: String,
        val formFactor: FormFactor,
        val mediaType: String = "movie",
        val mini: Boolean = false,
        val startsAfterLeaving: Boolean = false,
        val leftIn: Lifecycle.State = Lifecycle.State.CREATED,
        val playsOn: Boolean,
    )

    @Test
    fun `a tv video stops playing once the app is out of sight`() {
        val cases = listOf(
            Case("film", FormFactor.TV, playsOn = false),
            Case("live channel", FormFactor.TV, mediaType = "livetv", playsOn = false),
            Case("mini player", FormFactor.TV, mini = true, playsOn = false),
            Case("film still opening", FormFactor.TV, startsAfterLeaving = true, playsOn = false),
            Case("small window, still in sight", FormFactor.TV, leftIn = Lifecycle.State.STARTED, playsOn = true),
            Case("phone", FormFactor.Phone, playsOn = true),
            Case("desktop", FormFactor.Desktop, playsOn = true),
        )
        assertEquals(cases.associate { it.name to it.playsOn }, cases.associate { it.name to playingAfterLeaving(it) })
    }

    @Test
    fun `coming back leaves it paused until play is pressed`() = watching(Case("film", FormFactor.TV, playsOn = false)) { player ->
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        assertEquals(false, player.isPlaying.value)
        runOnUiThread { player.play() }
        waitForIdle()
        assertEquals(true, player.isPlaying.value)
    }

    private fun playingAfterLeaving(case: Case): Boolean {
        var playing = false
        watching(case) { player ->
            moveTo(case.leftIn)
            if (case.startsAfterLeaving) runOnUiThread { player.play() }
            waitForIdle()
            playing = player.isPlaying.value
        }
        return playing
    }

    private fun ComposeUiTest.moveTo(state: Lifecycle.State) {
        runOnUiThread { app.lifecycle.currentState = state }
        waitForIdle()
    }

    private fun watching(case: Case, test: ComposeUiTest.(FakePlayer) -> Unit) = runUiTest {
        val player = FakePlayer().apply {
            durationMs.value = 1_800_000
            currentMs.value = 600_000
            isPlaying.value = !case.startsAfterLeaving
            state.value = if (case.startsAfterLeaving) PlayerState.BUFFERING else PlayerState.PLAYING
        }
        val state = GlobalPlayerState().apply {
            mediaType = case.mediaType
            mediaId = "m-1"
            sessionId = "s-1"
            title = "Film"
            isFullscreen = !case.mini
            isMiniPlayer = case.mini
        }
        app.lifecycle.currentState = Lifecycle.State.RESUMED
        setContent {
            Box(Modifier.size(960.dp, 540.dp)) {
                CompositionLocalProvider(LocalLifecycleOwner provides app) {
                    FocusScopeHost(id = "test", store = FocusScopeStore()) {
                        KobappTheme(formFactor = case.formFactor) {
                            PersistentVideoSurface(
                                player = player,
                                state = state,
                                api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                                formFactor = case.formFactor,
                                onToggleFullscreen = null,
                                isFullscreen = true,
                                scope = CoroutineScope(Dispatchers.Unconfined),
                                videoSurface = { },
                            )
                        }
                    }
                }
            }
        }
        waitForIdle()
        test(player)
    }
}
