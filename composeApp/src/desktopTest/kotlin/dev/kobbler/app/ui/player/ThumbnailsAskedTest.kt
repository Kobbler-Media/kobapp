package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

private const val Path = "/api/v1/admin/playback/sessions/sess-1/thumbnails.vtt"

@OptIn(ExperimentalTestApi::class)
class ThumbnailsAskedTest {

    private fun asked(scene: Scene, tweak: GlobalPlayerState.() -> Unit = {}): Int {
        val hits = AtomicInteger()
        StubServer(SceneRoutes + (Path to { _: HttpExchange -> hits.incrementAndGet(); "" }), codes = mapOf(Path to 404)).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(scene, sceneState(scene).apply(tweak), stub.url, FormFactor.TV) }
                waitForIdle()
                mainClock.advanceTimeBy(5_500)
                Thread.sleep(500)
                waitForIdle()
            }
        }
        return hits.get()
    }

    @Test
    fun `a title's thumbnails are asked for once a round, and nothing off the air is asked for any`() {
        assertEquals(1, asked(Scene.Film))
        assertEquals(0, asked(Scene.Iptv))
        assertEquals(0, asked(Scene.Tuner))
        assertEquals(0, asked(Scene.Iptv) { mediaType = CatchupType; isLive = false })
    }
}
