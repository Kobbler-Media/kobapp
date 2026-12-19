package dev.kobbler.app.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.platform.Settings
import dev.kobbler.kobplayer.PlayerEngine
import dev.kobbler.kobplayer.playerEngines

// Device-level, not per profile: which engines load belongs to the build and the device.
const val KEY_PLAYER_ENGINE = "pref_player_engine"

fun playerEngineSetting(): PlayerEngine =
    PlayerEngine.fromKey(Settings.getString(KEY_PLAYER_ENGINE)).takeIf { it in playerEngines() } ?: playerEngines().first()

class PlayerEngineChoice {
    var chosen by mutableStateOf(playerEngineSetting())
        private set

    /** What the app's players are built on, and what the server is told this device can open. */
    var active by mutableStateOf(chosen)
        private set

    fun choose(engine: PlayerEngine) {
        chosen = engine
        Settings.putString(KEY_PLAYER_ENGINE, engine.key)
    }

    /** Changing engine replaces the video player, so a choice waits for the title on it to end. */
    fun settle(playing: Boolean) {
        if (!playing) active = chosen
    }
}

val playerEngineChoice by lazy { PlayerEngineChoice() }
