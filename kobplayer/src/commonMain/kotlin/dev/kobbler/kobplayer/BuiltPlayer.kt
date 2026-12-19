package dev.kobbler.kobplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * The player [build] makes for [config] on [context], null until it exists. Another config
 * replaces it, releasing the old one once nothing composed holds it.
 */
@Composable
fun rememberBuiltPlayer(config: PlayerConfig, context: CoroutineContext, build: suspend (PlayerConfig) -> Player): Player? {
    var player by remember { mutableStateOf<Player?>(null) }

    LaunchedEffect(config) {
        player = null
        // withContext drops its result when cancelled, and a dropped player would keep its native core.
        var unclaimed: Player? = null
        try {
            withContext(NonCancellable + context) { unclaimed = build(config) }
            player = unclaimed
            unclaimed = null
        } finally {
            unclaimed?.release()
        }
    }

    val current = player
    DisposableEffect(current) {
        onDispose { current?.release() }
    }

    return current
}
