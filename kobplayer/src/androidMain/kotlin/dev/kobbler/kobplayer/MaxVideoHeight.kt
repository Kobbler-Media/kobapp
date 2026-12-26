package dev.kobbler.kobplayer

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build

// Decoding 4K in software takes over a gigabyte, for which a TV stick kills everything else it runs.
actual fun deviceMaxVideoHeight(): Int? {
    val decodes4k = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
        !codec.isEncoder && codec.isHardware() &&
            MediaFormat.MIMETYPE_VIDEO_HEVC in codec.supportedTypes &&
            codec.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC).videoCapabilities?.isSizeSupported(3840, 2160) == true
    }
    return if (decodes4k) null else 1080
}

private fun MediaCodecInfo.isHardware() =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) isHardwareAccelerated
    else !name.startsWith("OMX.google.") && !name.startsWith("c2.android.")
