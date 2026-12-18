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

    @Test
    fun theDesktopPlaysThroughMpvWhenChosen() = withStored("mpv") {
        assertEquals(PlayerEngine.Mpv, playerEngineSetting())
    }

    @Test
    fun anUnknownChoiceFallsBackToTheDefault() = withStored("gstreamer") {
        assertEquals(PlayerEngine.Vlc, playerEngineSetting())
    }
}
