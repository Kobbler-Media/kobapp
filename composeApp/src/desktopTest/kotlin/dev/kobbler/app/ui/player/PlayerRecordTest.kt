package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import kotlin.test.Test
import kotlin.test.assertEquals

/** A recording belongs to its channel: changing channel leaves it running, coming back finds it. */
@OptIn(ExperimentalTestApi::class)
class PlayerRecordTest {

    private val record = "/api/v1/admin/livetv/sessions/live-1/record"
    private val stop = "/api/v1/admin/livetv/recordings/rec-9/stop"
    private val row = """{"id":"rec-9","channel_id":"c20","title":"Programme 200","status":"recording"}"""

    @Test
    fun `record follows the channel and can be stopped`() {
        DataCache.clear()
        val state = sceneState(Scene.Tuner)
        val here = state.live.channel!!
        StubServer(SceneRoutes + mapOf(record to { _ -> row }, stop to { _ -> row })).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(Scene.Tuner, state, stub.url, FormFactor.Phone, scenePlayer(Scene.Tuner).apply { isPlaying.value = false }) }
                waitForIdle()
                revealControls(FormFactor.Phone)
                onNodeWithContentDescription("Record").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { record in stub.requestBodies && state.live.recordings["c20"] == "rec-9" }
                waitForIdle()
                onNodeWithContentDescription("Stop recording").assertExists()

                runOnIdle { state.live.tuned(state.live.previous!!) }
                waitForIdle()
                onNodeWithContentDescription("Record").assertExists()

                runOnIdle { state.live.tuned(here) }
                waitForIdle()
                onNodeWithContentDescription("Stop recording").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { stop in stub.requestBodies }
                waitForIdle()
                onNodeWithContentDescription("Record").assertExists()
            }
        }
        DataCache.clear()
    }

    private class Elsewhere(val scene: Scene, val listing: String, val running: String, val none: String, val stop: String)

    @Test
    fun `a recording begun elsewhere is shown and can be stopped, and goes when it ends`() {
        val kinds = listOf(
            Elsewhere(Scene.Tuner, "/api/v1/admin/livetv/sessions/live-1/buffer", """{"live_edge_seconds":600.0,"recording_id":"rec-7"}""", """{"live_edge_seconds":600.0,"recording_id":null}""", "/api/v1/admin/livetv/recordings/rec-7/stop"),
            Elsewhere(Scene.Iptv, "/api/v1/admin/iptv/recordings", """[{"id":"rec-6","channel_id":"c1","status":"recording"},{"id":"rec-7","channel_id":"c20","status":"recording"}]""", "[]", "/api/v1/admin/iptv/recordings/rec-7/stop"),
        )
        for (kind in kinds) for (stopped in listOf(true, false)) {
            DataCache.clear()
            val state = sceneState(kind.scene)
            var answer = kind.running
            StubServer(SceneRoutes + mapOf(kind.listing to { _ -> answer }, kind.stop to { _ -> """{"id":"rec-7","channel_id":"c20","title":"Programme 200","status":"completed"}""" })).use { stub ->
                runUiTest(width = 960, height = 540) {
                    setContent { ScenePlayer(kind.scene, state, stub.url, FormFactor.Phone, scenePlayer(kind.scene).apply { isPlaying.value = false }) }
                    waitForIdle()
                    revealControls(FormFactor.Phone)
                    waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithContentDescription("Stop recording").fetchSemanticsNodes().isNotEmpty() }
                    if (stopped) {
                        onNodeWithContentDescription("Stop recording").performClick()
                        waitUntil(timeoutMillis = UiTimeoutMs) { kind.stop in stub.requestBodies }
                    } else {
                        answer = kind.none
                        mainClock.advanceTimeBy(31_000)
                    }
                    waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithContentDescription("Record").fetchSemanticsNodes().isNotEmpty() }
                }
            }
        }
        DataCache.clear()
    }

    @Test
    fun `an IPTV channel records the programme that is on`() {
        DataCache.clear()
        val state = sceneState(Scene.Iptv)
        val start = "/api/v1/admin/iptv/recordings/from-epg"
        StubServer(SceneRoutes + mapOf(
            start to { _ -> """{"id":"rec-8","channel_id":"c20","status":"scheduled"}""" },
            "/api/v1/admin/iptv/recordings" to { _ -> "[]" },
        )).use { stub ->
            runUiTest(width = 960, height = 540) {
                setContent { ScenePlayer(Scene.Iptv, state, stub.url, FormFactor.Phone, scenePlayer(Scene.Iptv).apply { isPlaying.value = false }) }
                waitForIdle()
                revealControls(FormFactor.Phone)
                onNodeWithContentDescription("Record").performClick()
                waitUntil(timeoutMillis = UiTimeoutMs) { state.live.recordings["c20"] == "rec-8" }
                assertEquals("""{"epg_id":"g20-0"}""", stub.requestBodies[start])
                mainClock.advanceTimeBy(31_000)
                waitForIdle()
                onNodeWithContentDescription("Stop recording").assertExists()
            }
        }
        DataCache.clear()
    }
}
