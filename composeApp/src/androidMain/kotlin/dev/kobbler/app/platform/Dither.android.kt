package dev.kobbler.app.platform

import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.nativePaint

actual fun Paint.dither() {
    nativePaint.isDither = true
}
