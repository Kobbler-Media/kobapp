package dev.kobbler.app.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.kobbler.app.data.AppForeground
import dev.kobbler.app.platform.FormFactor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Sound holds no screen awake, so unlike video it has to outlast the screensaver. */
@Composable
internal fun PauseSoundOnceLeft(formFactor: FormFactor, isPlaying: Flow<Boolean>, pause: () -> Unit) {
    if (formFactor != FormFactor.TV) return
    LaunchedEffect(isPlaying) {
        combine(AppForeground.left, isPlaying) { left, playing -> left && playing }.collect { unattended ->
            if (unattended && !pictureInPictureSetting(formFactor)) pause()
        }
    }
}
