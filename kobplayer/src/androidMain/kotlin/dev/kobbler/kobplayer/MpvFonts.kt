package dev.kobbler.kobplayer

import android.content.Context
import android.system.Os
import java.io.File

private val systemFonts = listOf(
    "Roboto-Regular.ttf" to "Roboto",
    "RobotoStatic-Regular.ttf" to "Roboto",
    "DroidSans.ttf" to "Droid Sans",
)

internal class MpvFonts(val dir: File, val family: String)

/**
 * A fonts directory for libass, which kobmpv builds without fontconfig: Android has no config
 * for it. libass reads every font it is given into memory, so it gets one system face by link,
 * not /system/fonts; a title's own attached fonts still come from the file.
 */
internal fun mpvFonts(context: Context): MpvFonts {
    val dir = File(context.cacheDir, "mpv-fonts").apply { mkdirs() }
    val (font, family) = systemFonts.firstOrNull { File("/system/fonts", it.first).exists() } ?: systemFonts.first()
    val link = File(dir, font)
    if (!link.exists()) runCatching { Os.symlink(File("/system/fonts", font).path, link.path) }
    return MpvFonts(dir, family)
}
