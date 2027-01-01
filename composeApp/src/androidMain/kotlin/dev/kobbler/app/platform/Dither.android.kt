package dev.kobbler.app.platform

import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asFrameworkPaint

actual fun Paint.dither() {
    asFrameworkPaint().isDither = true
}
