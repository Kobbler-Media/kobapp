@file:OptIn(ExperimentalForeignApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCClass
import platform.CoreGraphics.CGRectMake
import platform.QuartzCore.CAEAGLLayer
import platform.UIKit.UIColor
import platform.UIKit.UIScreen
import platform.UIKit.UIView
import platform.UIKit.UIViewMeta

/** A view whose own layer mpv's picture is drawn into. */
internal class MpvGlView(private var renderer: MpvGlRenderer) : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {

    init {
        backgroundColor = UIColor.blackColor
        userInteractionEnabled = false
        layer.opaque = true
    }

    fun drawWith(fresh: MpvGlRenderer) {
        renderer = fresh
        setNeedsLayout()
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        val layer = layer as CAEAGLLayer
        layer.contentsScale = window?.screen?.scale ?: UIScreen.mainScreen.scale
        renderer.attach(layer)
    }

    companion object : UIViewMeta() {
        override fun layerClass(): ObjCClass = CAEAGLLayer
    }
}
