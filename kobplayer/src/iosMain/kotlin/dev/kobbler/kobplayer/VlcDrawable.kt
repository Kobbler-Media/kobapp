@file:OptIn(ExperimentalForeignApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRect
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth

internal class VlcDrawable(frame: CValue<CGRect>) : UIView(frame = frame) {

    init {
        autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        userInteractionEnabled = false
    }

    // VLC sizes its view before adding it, so a rotation in between would leave it the wrong size for good.
    override fun layoutSubviews() {
        super.layoutSubviews()
        subviews.forEach { (it as UIView).setFrame(bounds) }
    }
}
