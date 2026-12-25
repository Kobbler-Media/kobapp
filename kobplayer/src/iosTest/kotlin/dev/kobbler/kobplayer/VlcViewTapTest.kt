@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ExportObjCClass
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIView
import kotlin.test.Test
import kotlin.test.assertEquals

class VlcViewTapTest {

    @ExportObjCClass
    private class VlcView : UIView(frame = CGRectMake(0.0, 0.0, 874.0, 402.0)) {
        val taps = mutableListOf<Pair<Double, Double>>()

        @ObjCAction
        fun tapRecognized(recognizer: UITapGestureRecognizer) {
            taps += recognizer.locationInView(this).useContents { x to y }
        }
    }

    @Test
    fun theViewVlcAddedHearsOfEachTap() {
        val vlc = VlcView()
        val drawable = UIView().apply { addSubview(vlc) }
        repeat(100) { tapVlcView(drawable, 239.0, it.toDouble()) }
        assertEquals(List(100) { 239.0 to it.toDouble() }, vlc.taps)
    }
}
