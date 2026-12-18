package dev.kobbler.app.ui.player

import dev.kobbler.app.platform.Settings
import dev.kobbler.kobplayer.PlayerEngine
import dev.kobbler.kobplayer.playerEngines

// Device-level, not per profile: which engines load belongs to the build and the device.
const val KEY_PLAYER_ENGINE = "pref_player_engine"

fun playerEngineSetting(): PlayerEngine =
    PlayerEngine.fromKey(Settings.getString(KEY_PLAYER_ENGINE)).takeIf { it in playerEngines() } ?: playerEngines().first()

/**
 * The engine this launch plays through. The app's one video player is built once, so a change
 * applies from the next launch, and the server is told what this one can open until then.
 */
val activePlayerEngine: PlayerEngine by lazy { playerEngineSetting() }
