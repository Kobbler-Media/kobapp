package dev.kobbler.kobplayer

import platform.UIKit.UIView

internal interface UIKitVideo {
    /** The view the picture goes into, made on first use. Main thread. */
    fun videoView(): UIView
}
