package dev.kobbler.app.ui.player

import dev.kobbler.app.platform.Settings
import dev.kobbler.kobplayer.PlayerEngine
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerEngineSettingTest {

    private fun withStored(stored: String?, block: () -> Unit) {
        val previous = Settings.getString(KEY_PLAYER_ENGINE)
        try {
            if (stored == null) Settings.remove(KEY_PLAYER_ENGINE) else Settings.putString(KEY_PLAYER_ENGINE, stored)
            block()
        } finally {
            if (previous != null) Settings.putString(KEY_PLAYER_ENGINE, previous) else Settings.remove(KEY_PLAYER_ENGINE)
        }
    }

    @Test
    fun unsetPlaysThroughVlc() = withStored(null) {
        assertEquals(PlayerEngine.Vlc, playerEngineSetting())
    }

    // A choice carried over from a device that offers it (a restored backup) must not pick an
    // engine this build cannot load; the desktop offers VLC alone.
    @Test
    fun anEngineThisPlatformLacksFallsBackToTheDefault() = withStored("mpv") {
        assertEquals(PlayerEngine.Vlc, playerEngineSetting())
    }
}
