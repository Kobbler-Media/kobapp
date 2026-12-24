package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.FocusScopeStore
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The server only lets contributors and admins turn a stream into a library file. */
@OptIn(ExperimentalTestApi::class)
class PlayerKeepTest {

    private fun keepLines(canWant: Boolean): Int {
        val player = FakePlayer().apply { durationMs.value = 1_380_000L }
        val state = GlobalPlayerState().apply {
            mediaType = "movie"
            mediaId = "m1"
            sessionId = "s1"
            title = "Film"
            isDebrid = true
        }
        var found = 0
        runUiTest {
            setContent {
                Box(Modifier.size(960.dp, 540.dp)) {
                    FocusScopeHost(id = "test", store = FocusScopeStore()) {
                        KobappTheme(formFactor = FormFactor.Phone) {
                            FullscreenVideoPlayer(
                                player = player,
                                state = state,
                                api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token", canWant = canWant),
                                formFactor = FormFactor.Phone,
                                onBack = {},
                                isFullscreen = true,
                                videoSurface = { },
                            )
                        }
                    }
                }
            }
            waitForIdle()
            revealControls(FormFactor.Phone)
            val more = onAllNodes(hasContentDescription("More"))
            if (more.fetchSemanticsNodes().isNotEmpty()) more.onFirst().performClick()
            waitForIdle()
            val keep = hasText("Keep in library") or hasContentDescription("Keep in library")
            found = onAllNodes(keep, useUnmergedTree = true).fetchSemanticsNodes().size
        }
        return found
    }

    @Test
    fun `a contributor can keep the stream from the player`() {
        assertTrue(keepLines(canWant = true) > 0, "no Keep in the More menu")
    }

    @Test
    fun `a viewer is not offered Keep in the player`() {
        assertEquals(0, keepLines(canWant = false))
    }
}
