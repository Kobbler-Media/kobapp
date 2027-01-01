package dev.kobbler.app.platform

import androidx.compose.ui.graphics.Paint

/** Long fades between near colours show as bands in 8 bits unless they are dithered, which Skia leaves off. */
expect fun Paint.dither()
