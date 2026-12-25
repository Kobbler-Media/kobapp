@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ExportObjCClass
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGPointMake
import platform.Foundation.NSSelectorFromString
import platform.Foundation.performSelectorOnMainThread
import platform.UIKit.UIGestureRecognizerState
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIView

// libVLC has no call for a tap: its own view (VLCVideoUIView) listens for one and hands the point
// to the disc. Compose takes every touch first, so the view is told of ours.
private val vlcTap = NSSelectorFromString("tapRecognized:")

@ExportObjCClass
private class TapAt(private val x: Double, private val y: Double) : UITapGestureRecognizer(target = null, action = null) {
    override fun state(): UIGestureRecognizerState = UIGestureRecognizerStateEnded
    override fun locationInView(view: UIView?): CValue<CGPoint> = CGPointMake(x, y)
}

/** Main thread. */
internal fun tapVlcView(drawable: UIView, x: Double, y: Double) {
    val vlc = drawable.subviews.firstOrNull { (it as UIView).respondsToSelector(vlcTap) } as? UIView ?: return
    // Plain performSelector hands back an object, and this method has none to return.
    vlc.performSelectorOnMainThread(vlcTap, withObject = TapAt(x, y), waitUntilDone = true)
}
