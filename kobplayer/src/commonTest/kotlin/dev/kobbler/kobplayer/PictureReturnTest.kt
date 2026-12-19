package dev.kobbler.kobplayer

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PictureReturnTest {

    private class Player(private val test: TestScope, state: PlayerState) {
        val state = MutableStateFlow(state)
        val picture = PictureReturn(test.backgroundScope, this.state)

        fun lifts(afterMs: Long = 0): Int {
            test.advanceTimeBy(afterMs)
            test.runCurrent()
            return picture.returns.value
        }
    }

    private fun player(state: PlayerState, test: Player.() -> Unit) = runTest { Player(this, state).test() }

    @Test
    fun aPausedTitleKeepsTheHeldFrame() = player(PlayerState.PAUSED) {
        picture.surfaceLost()
        picture.surfaceBack()
        picture.clockReported()
        assertEquals(0, lifts(), "lifted by a clock report with nothing drawn")
        assertEquals(0, lifts(afterMs = 60_000), "given up on while paused")
    }

    @Test
    fun playingOnLiftsItWithTheFirstPicture() = player(PlayerState.PAUSED) {
        picture.surfaceBack()
        picture.clockReported()
        lifts(afterMs = 10_000)
        state.value = PlayerState.PLAYING
        assertEquals(0, lifts(), "lifted before a picture")
        picture.clockReported()
        assertEquals(1, lifts())
    }

    @Test
    fun aPictureDrawnWhilePausedIsEnoughOncePlaying() = player(PlayerState.PAUSED) {
        picture.surfaceBack()
        picture.pictureDrawn()
        assertEquals(0, lifts())
        state.value = PlayerState.PLAYING
        assertEquals(1, lifts())
    }

    @Test
    fun aSeekWhilePausedShowsItsOwnPicture() = player(PlayerState.PAUSED) {
        picture.surfaceBack()
        picture.pictureDrawn()
        lifts()
        picture.sought()
        assertEquals(0, lifts(), "lifted by the picture from before the seek")
        picture.clockReported()
        assertEquals(1, lifts())
    }

    @Test
    fun aPlayingTitleLiftsItWithAPictureOrGivesUp() {
        player(PlayerState.PLAYING) {
            picture.surfaceBack()
            assertEquals(0, lifts())
            picture.clockReported()
            assertEquals(1, lifts())
        }
        player(PlayerState.PLAYING) {
            picture.surfaceBack()
            assertEquals(1, lifts(afterMs = PictureReturnTimeoutMs + 1))
        }
    }

    @Test
    fun aReopenLiftsItEvenHeldPaused() = player(PlayerState.PAUSED) {
        picture.surfaceBack()
        lifts()
        state.value = PlayerState.LOADING
        picture.opening()
        state.value = PlayerState.PAUSED
        picture.pictureDrawn()
        assertEquals(1, lifts())
    }

    @Test
    fun nothingLiftsItWhileTheSurfaceIsAway() = player(PlayerState.PLAYING) {
        picture.surfaceBack()
        picture.surfaceLost()
        picture.opening()
        picture.pictureDrawn()
        assertEquals(0, lifts(afterMs = 60_000))
        picture.surfaceBack()
        assertEquals(0, lifts(), "lifted by a picture from before the surface was back")
    }
}
