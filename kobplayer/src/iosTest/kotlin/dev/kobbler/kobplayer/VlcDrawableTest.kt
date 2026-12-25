@file:OptIn(ExperimentalForeignApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import kotlin.test.Test
import kotlin.test.assertEquals

class VlcDrawableTest {

    private val portrait = 402.0 to 874.0
    private val landscape = 874.0 to 402.0

    private fun rect(size: Pair<Double, Double>) = CGRectMake(0.0, 0.0, size.first, size.second)

    @Test
    fun vlcsViewFillsTheDrawableWhateverSizeItWasMadeFor() {
        for (madeFor in listOf(0.0 to 0.0, portrait, landscape)) for (addedAt in listOf(portrait, landscape)) {
            val drawable = VlcDrawable(rect(addedAt))
            val vlc = UIView(frame = rect(madeFor)).apply {
                autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
            }
            drawable.addSubview(vlc)
            drawable.setFrame(rect(landscape))
            drawable.layoutIfNeeded()
            val filled = vlc.frame.useContents { listOf(origin.x, origin.y, size.width, size.height) }
            assertEquals(listOf(0.0, 0.0, 874.0, 402.0), filled, "made for $madeFor, added at $addedAt")
        }
    }
}
