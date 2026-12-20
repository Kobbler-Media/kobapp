package dev.kobbler.kobplayer

import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlinx.coroutines.flow.StateFlow

/** A player [VideoSurface] lays out and hands its SurfaceView to, whichever engine draws into it. */
internal interface SurfacePlayer : Player {
    /** The decoder fills the surface itself with the whole picture, whatever window the player was given. */
    val surfaceHoldsWholePicture: StateFlow<Boolean>
    val contentFrameRate: StateFlow<Float>
    val modeSwitchAllowed: StateFlow<Boolean>
    val matchDisplayRefresh: StateFlow<Boolean>
    val pictureCrop: StateFlow<PictureCrop?>
    /** Bumped once a surface that came back has been drawn into again, or given up on. */
    val pictureReturns: StateFlow<Int>
    /** Bumped when the player needs a new SurfaceView, not just a new surface. */
    val surfaceEpoch: StateFlow<Int>
    var subtitlesView: SurfaceView?

    fun onSurfaceCreated(holder: SurfaceHolder)
    fun onSurfaceSize(width: Int, height: Int)
    /** The window subtitles are laid out in, and the part of the picture behind it, once its size is known. */
    fun onWindow(width: Int, height: Int, part: PictureCrop?)
    fun onSurfaceDestroyed(holder: SurfaceHolder)
}
