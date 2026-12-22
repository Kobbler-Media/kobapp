package dev.kobbler.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import kotlin.time.Duration.Companion.minutes

// Only a wait that is going to fail runs this long. A tight one fails healthy tests whenever
// the machine is busy with another build, because the first frame and the first stub
// response are wall-clock work that load stretches.
const val UiTimeoutMs = 60_000L

@OptIn(ExperimentalTestApi::class)
fun runUiTest(width: Int = 1024, height: Int = 768, block: suspend DesktopComposeUiTest.() -> Unit) =
    runDesktopComposeUiTest(width = width, height = height, testTimeout = 5.minutes, block = block)

/**
 * Lets [millis] of real time go by with the UI running. Its coroutines only resume when the test
 * advances the clock, so a bare Thread.sleep would hold back the very thing a test waits to rule out.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.runFor(millis: Long) {
    val until = System.nanoTime() + millis * 1_000_000
    while (System.nanoTime() < until) {
        mainClock.advanceTimeByFrame()
        Thread.sleep(10)
    }
    waitForIdle()
}
