package dev.kobbler.kobplayer

import androidx.compose.runtime.MutableIntState
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Rect

/** Where a desktop player's pictures come out, as [VideoSurface] shows them. */
internal interface DesktopVideo {
    /** Bumped for every new picture, so the surface redraws. */
    val frameVersion: MutableIntState

    /** The size of the window the UI shows [part] of the picture in, which the player renders at. */
    fun reportSize(width: Int, height: Int, part: PictureCrop = WholePicture)

    /** The size of the newest rendered picture's textures. */
    val renderSize: Pair<Int, Int>?

    /** Render thread only; false when there is no picture to draw. */
    fun draw(canvas: Canvas, dst: Rect, host: GlHost): Boolean
}

internal interface DesktopVideoPlayer : Player {
    /** Null for an audio-only player. */
    val video: DesktopVideo?
    val pictureCrop: StateFlow<PictureCrop?>
}

internal const val MaxVideoTextureSize = 8192
