package dev.kobbler.app.platform.linux

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Media keys and the desktop's player controls drive the player, which only takes commands
 * from the app's main thread. Under Nucleus that is its Tao thread, not AWT's event thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionBusDispatchTest {

    @Test
    fun `desktop media controls reach the player on the app's main thread`() {
        val main = Executors.newSingleThreadExecutor { Thread(it, "app-main") }
        Dispatchers.setMain(main.asCoroutineDispatcher())
        try {
            val ranOn = CompletableFuture<String>()
            SessionBus.dispatchToMain { ranOn.complete(Thread.currentThread().name) }
            assertEquals("app-main", ranOn.get(5, TimeUnit.SECONDS))
        } finally {
            Dispatchers.resetMain()
            main.shutdown()
        }
    }
}
