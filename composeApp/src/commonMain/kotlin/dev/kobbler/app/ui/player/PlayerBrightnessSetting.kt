package dev.kobbler.app.ui.player

import dev.kobbler.app.platform.Settings

// Device-level, not per profile: how bright is bright enough belongs to the screen.
internal const val KEY_PLAYER_BRIGHTNESS = "pref_player_brightness"
internal const val KEY_PLAYER_BRIGHTNESS_LEVEL = "pref_player_brightness_level"

/** What a phone's screen does when the player opens. A drag on the picture changes it from there. */
enum class PlayerBrightness(val key: String, val label: String) {
    Phone("phone", "Same as phone"),
    Remembered("remembered", "Remember what I set"),
    Full("full", "Always full"),
    ;

    /** Null leaves the screen to the phone. */
    internal fun opensAt(): Float? = when (this) {
        Phone -> null
        Remembered -> Settings.getString(KEY_PLAYER_BRIGHTNESS_LEVEL)?.toFloatOrNull()?.coerceIn(0f, 1f)
        Full -> 1f
    }

    internal fun keep(level: Float) {
        if (this == Remembered) Settings.putString(KEY_PLAYER_BRIGHTNESS_LEVEL, level.toString())
    }
}

fun playerBrightnessSetting(): PlayerBrightness =
    Settings.getString(KEY_PLAYER_BRIGHTNESS).let { key -> PlayerBrightness.entries.firstOrNull { it.key == key } } ?: PlayerBrightness.Phone
