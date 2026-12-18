package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.data.AppForeground
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.runUiTest
import dev.kobbler.app.ui.player.audiobook.AudiobookAutoSave
import io.ktor.client.HttpClient
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

private const val AUDIO_POSITION = "/api/v1/admin/books/b1/audio-position"

@OptIn(ExperimentalTestApi::class)
class AudiobookSaveTest {

    private class Rig(failFirst: Int) : AutoCloseable {
        val attempts = AtomicInteger()
        val stub = StubServer(
            routes = mapOf(AUDIO_POSITION to { _ -> "{}" }),
            codeFor = { path, _ -> if (path == AUDIO_POSITION && attempts.incrementAndGet() <= failFirst) 503 else null },
        )
        val book = listeningBook(KobblerApi(HttpClient(), stub.url, "token"), FakePlayer(), PendingSaves(ProgressSaveScope) { 20.milliseconds })
        override fun close() = stub.close()
    }

    @Test
    fun `a refused save is retried until it lands`() = Rig(failFirst = 2).use { rig ->
        rig.book.saveProgress()
        repeat(200) { if (rig.attempts.get() < 3) Thread.sleep(20) }
        Thread.sleep(200)
        assertEquals(3, rig.attempts.get())
    }

    @Test
    fun `leaving the app saves the place, playing or paused`() = Rig(failFirst = 0).use { rig ->
        rig.book.player.pause()
        try {
            runUiTest {
                setContent { AudiobookAutoSave(rig.book) }
                waitForIdle()
                assertEquals(0, rig.attempts.get())
                AppForeground.set(false)
                waitUntil(timeoutMillis = 5_000) { AUDIO_POSITION in rig.stub.requestBodies }
            }
        } finally {
            AppForeground.set(true)
        }
        assertEquals(true, rig.stub.requestBodies[AUDIO_POSITION]!!.contains("\"file_id\":\"f2\""))
    }
}
