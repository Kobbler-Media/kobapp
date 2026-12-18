package dev.kobbler.kobplayer

import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlinx.coroutines.flow.StateFlow

/** A player [VideoSurface] lays out and hands its SurfaceView to, whichever engine draws into it. */
internal interface SurfacePlayer : Player {
    val decodedPicture: StateFlow<DecodedPicture?>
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
    fun onSurfaceDestroyed(holder: SurfaceHolder)
}
