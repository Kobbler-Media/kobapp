package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.components.DataCache
import kotlin.test.Test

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
}
