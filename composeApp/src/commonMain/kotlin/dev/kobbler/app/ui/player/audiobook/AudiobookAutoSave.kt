package dev.kobbler.app.ui.player.audiobook

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.kobbler.app.data.AppForeground
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

@Composable
internal fun AudiobookAutoSave(state: AudiobookPlayerState) {
    LaunchedEffect(state.player) {
        while (true) {
            delay(30_000)
            if (state.player.currentMs.value > 0 && state.player.isPlaying.value) {
                state.saveProgress()
            }
        }
    }
    // Backgrounded is where the OS may kill the app, and a paused book has nothing else that saves it.
    LaunchedEffect(state) {
        AppForeground.state.drop(1).filter { !it }.collect {
            if (state.player.currentMs.value > 0) state.saveProgress()
        }
    }
}
