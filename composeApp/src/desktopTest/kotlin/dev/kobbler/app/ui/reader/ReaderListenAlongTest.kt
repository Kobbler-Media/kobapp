package dev.kobbler.app.ui.reader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.player.FakePlayer
import dev.kobbler.app.ui.player.LocalSharedAudioPlayer
import dev.kobbler.app.ui.player.SharedAudioPlayer
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobplayer.PlayerConfig
import dev.kobbler.kobplayer.PlayerEngine
import io.ktor.client.HttpClient
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Listening along plays through the app's one audio player, built the first time anything
 * needs audio and kept after: a reader that made its own crashed on Android, and one made
 * per press paid for a whole libVLC each time.
 */
@OptIn(ExperimentalTestApi::class)
class ReaderListenAlongTest {

    private class Rig {
        val made = mutableListOf<Pair<PlayerConfig, FakePlayer>>()
        val open = mutableStateOf(true)
        val audio = SharedAudioPlayer(PlayerEngine.Mpv) { config -> FakePlayer().also { made += config to it } }
    }

    private fun tvReader(formFactor: FormFactor = FormFactor.TV, test: ComposeUiTest.(Rig) -> Unit) {
        val id = "listen-${UUID.randomUUID()}"
        val server = StubServer(
            packRoutes(id, listOf(textChapter("Chapter 1", "Words."))) + mapOf(
                "/api/v1/admin/books/$id/reader-progress" to { _ -> """{"progress_percent":0}""" },
                "/api/v1/admin/books/$id/read-along-data" to { _ -> "{}" },
                "/api/v1/admin/books/$id/audio-files" to { _ ->
                    """[{"id":"f1","file_index":0,"format":"mp3","file_name":"one.mp3"}]"""
                },
                "/api/v1/admin/playback/tokens" to { _ -> """{"token":"pt"}""" },
            ),
        )
        try {
            runUiTest(width = 960, height = 540) {
                val rig = Rig()
                setContent {
                    KobappTheme(formFactor = formFactor) {
                        CompositionLocalProvider(LocalSharedAudioPlayer provides rig.audio) {
                            if (rig.open.value) {
                                ReaderScreen(
                                    book = Book(id = id, title = "Both Ways", author = "A", coverUrl = "", hasAudiobook = true, formats = listOf("epub")),
                                    api = KobblerApi(HttpClient(), server.url, "t"),
                                    formFactor = formFactor,
                                    onBack = {},
                                )
                            }
                        }
                    }
                }
                waitUntil(timeoutMillis = UiTimeoutMs) {
                    onAllNodesWithText("Ch ", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                waitForIdle()
                test(rig)
            }
        } finally {
            server.close()
        }
    }

    private fun ComposeUiTest.pressListenAlong() {
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.DirectionUp) }
        waitForIdle()
        onNodeWithContentDescription("Listen Along").requestFocus()
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
    }

    private fun ComposeUiTest.startListening(rig: Rig): FakePlayer {
        pressListenAlong()
        waitUntil(timeoutMillis = UiTimeoutMs) { rig.made.singleOrNull()?.second?.calls?.contains("play") == true }
        val (config, player) = rig.made.single()
        assertTrue(config.audioOnly, "listen-along asked for a video player")
        assertEquals(PlayerEngine.Mpv, config.engine, "listen-along ignored the player engine setting")
        assertTrue(player.loadedUrl.orEmpty().contains("f1"), "listen-along loaded ${player.loadedUrl}, not the audiobook")
        return player
    }

    @Test
    fun `no audio player is built until something plays audio`() = tvReader { rig ->
        assertEquals(0, rig.made.size, "opening the reader built an audio player")
    }

    @Test
    fun `pressing the headphones again stops the audio, and the next press reuses the player`() = tvReader { rig ->
        val player = startListening(rig)
        pressListenAlong()
        waitUntil(timeoutMillis = UiTimeoutMs) { !player.isPlaying.value }
        assertTrue(!player.released, "the shared player was released, not stopped")
        pressListenAlong()
        waitUntil(timeoutMillis = UiTimeoutMs) { player.calls.count { it == "play" } >= 2 }
        assertEquals(1, rig.made.size, "a second audio player was built")
    }

    @Test
    fun `leaving the reader stops listening along`() = tvReader { rig ->
        val player = startListening(rig)
        rig.open.value = false
        waitForIdle()
        assertTrue(!player.isPlaying.value, "listen-along kept playing after the reader closed")
        assertTrue(!player.released, "the shared player went with the reader")
    }

    private fun ComposeUiTest.press(keys: List<Key>) = keys.forEach { key ->
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.assertOn(what: SemanticsMatcher) = onNode(isFocused() and what).assertExists()

    private val playPause = hasContentDescription("Play/Pause")
    private val back = hasContentDescription("Back 30s")
    private val forward = hasContentDescription("Forward 10s")
    private val speed = hasText("1.0x")
    private val position = hasText("Ch 1/1", substring = true)

    @Test
    fun `the listening controls are walked with the arrows`() {
        val walk = listOf(
            Key.DirectionDown to playPause,
            Key.DirectionLeft to back,
            Key.DirectionRight to playPause,
            Key.DirectionRight to forward,
            Key.DirectionRight to speed,
            Key.DirectionRight to hasContentDescription("Stop"),
            Key.DirectionLeft to speed,
            Key.DirectionLeft to forward,
            Key.DirectionLeft to playPause,
            Key.DirectionDown to position,
            Key.DirectionUp to playPause,
        )
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) tvReader(formFactor) { rig ->
            val player = startListening(rig)
            press(listOf(Key.DirectionDown))
            for ((key, target) in walk) {
                press(listOf(key))
                assertOn(target)
            }
            press(listOf(Key.Enter))
            waitUntil("$formFactor: OK did not pause", UiTimeoutMs) { !player.isPlaying.value }
            press(listOf(Key.DirectionUp, Key.DirectionDown))
            assertOn(playPause)
        }
    }

    @Test
    fun `left and right never leave the bar they are pressed on`() {
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) tvReader(formFactor) { rig ->
            startListening(rig)
            press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
            assertOn(position)
            press(listOf(Key.DirectionLeft))
            assertOn(position)
            press(listOf(Key.DirectionUp, Key.DirectionLeft, Key.DirectionLeft))
            assertOn(back)
            press(List(5) { Key.DirectionRight })
            assertOn(hasContentDescription("Stop"))
            press(listOf(Key.DirectionUp, Key.DirectionUp))
            press(List(8) { Key.DirectionLeft })
            assertOn(hasContentDescription(if (formFactor == FormFactor.TV) "Listen Along" else "Back"))
            press(List(8) { Key.DirectionRight })
            assertOn(hasContentDescription("Settings"))
        }
    }

    @Test
    fun `the audio skips back and forward from the bar, never past its ends`() {
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) tvReader(formFactor) { rig ->
            val player = startListening(rig)
            fun skip(vararg keys: String, from: Long, to: Long) {
                player.currentMs.value = from
                waitForIdle()
                press(keys.map { if (it == "ok") Key.Enter else if (it == "left") Key.DirectionLeft else Key.DirectionRight })
                assertEquals(to, player.currentMs.value, "$formFactor: skipped from $from")
            }
            press(listOf(Key.DirectionDown, Key.DirectionDown, Key.Enter))
            waitUntil(timeoutMillis = UiTimeoutMs) { !player.isPlaying.value }
            player.durationMs.value = 600_000
            skip("left", "ok", from = 100_000, to = 70_000)
            skip("ok", from = 20_000, to = 0)
            skip("right", "right", "ok", from = 100_000, to = 110_000)
            skip("ok", from = 595_000, to = 600_000)
        }
    }

    @Test
    fun `stopping from the bar gives the page its keys back`() {
        for (formFactor in listOf(FormFactor.TV, FormFactor.Desktop)) tvReader(formFactor) { rig ->
            startListening(rig)
            press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter))
            waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodes(playPause).fetchSemanticsNodes().isEmpty() }
            press(listOf(Key.DirectionDown))
            if (formFactor == FormFactor.TV) onNodeWithText("Table of Contents").assertExists() else assertOn(position)
        }
    }
}
