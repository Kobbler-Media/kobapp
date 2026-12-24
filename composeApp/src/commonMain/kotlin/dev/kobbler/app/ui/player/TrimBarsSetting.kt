package dev.kobbler.app.ui.player

import androidx.compose.runtime.mutableStateOf
import dev.kobbler.app.data.PictureArea
import dev.kobbler.app.platform.Settings
import dev.kobbler.kobplayer.PictureCrop

// Device-level, not per profile: whether bars are worth trimming depends on the screen's shape.
private const val KEY_TRIM_BLACK_BARS = "pref_trim_black_bars"

private val trimBlackBarsState by lazy { mutableStateOf(Settings.getString(KEY_TRIM_BLACK_BARS) == "true") }

var trimBlackBars: Boolean
    get() = trimBlackBarsState.value
    set(value) {
        trimBlackBarsState.value = value
        Settings.putString(KEY_TRIM_BLACK_BARS, value.toString())
    }

fun PictureArea.toCrop() = PictureCrop(x, y, width, height)

internal fun GlobalPlayerState.pictureCrop(): PictureCrop? = picture?.takeIf { trimBlackBars }?.toCrop()
