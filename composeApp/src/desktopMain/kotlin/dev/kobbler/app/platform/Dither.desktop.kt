package dev.kobbler.app.platform

import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.skiaPaint

actual fun Paint.dither() {
    skiaPaint.isDither = true
}
