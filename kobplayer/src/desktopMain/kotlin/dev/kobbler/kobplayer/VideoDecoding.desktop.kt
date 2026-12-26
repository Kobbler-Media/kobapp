package dev.kobbler.kobplayer

import java.io.File

actual fun videoDecoderChoices(): List<VideoDecoderChoice> =
    if (System.getProperty("os.name").startsWith("Linux")) {
        linuxDecoderChoices(renderNodes())
    } else {
        listOf(VideoDecoderChoice(VideoDecoding.Auto, "Auto"), VideoDecoderChoice(VideoDecoding.Software, "Software (CPU)"))
    }

private fun renderNodes(): List<Pair<String, String?>> =
    File("/sys/class/drm").listFiles { f -> f.name.startsWith("renderD") }.orEmpty()
        .sortedBy { it.name }
        .map { node -> "/dev/dri/${node.name}".let { it to pciVendor(it) } }

internal fun pciVendor(device: String): String? =
    runCatching { File("/sys/class/drm/${device.substringAfterLast('/')}/device/vendor").readText().trim() }.getOrNull()

internal const val NvidiaPciVendor = "0x10de"

internal fun linuxDecoderChoices(nodes: List<Pair<String, String?>>): List<VideoDecoderChoice> {
    val vendors = nodes.map { (_, id) -> vendorName(id) }
    val gpus = nodes.mapIndexed { i, (device, _) ->
        val vendor = vendors[i]
        val label = if (vendor != null && vendors.count { it == vendor } == 1) {
            "$vendor GPU"
        } else {
            "${vendor?.let { "$it " } ?: ""}GPU (${device.substringAfterLast('/')})"
        }
        VideoDecoderChoice(VideoDecoding.Gpu(device), label)
    }
    return listOf(VideoDecoderChoice(VideoDecoding.Auto, "Auto")) + gpus +
        VideoDecoderChoice(VideoDecoding.Software, "Software (CPU)")
}

private fun vendorName(pciVendor: String?): String? = when (pciVendor?.lowercase()) {
    "0x8086" -> "Intel"
    NvidiaPciVendor -> "NVIDIA"
    "0x1002" -> "AMD"
    else -> null
}

actual fun deviceDecodesInterlaced(engine: PlayerEngine): Boolean = true

// LibVLC tone-maps HDR itself, but never applies a Dolby Vision RPU.
actual fun deviceHdrFormats(): List<String> = listOf("hdr10", "hlg")

actual fun deviceMaxVideoHeight(): Int? = null

actual fun deviceDiscFormats(engine: PlayerEngine): List<String> = listOf("bluray")

// kobmpv builds libmpv for Linux only.
actual fun playerEngines(): List<PlayerEngine> =
    if (System.getProperty("os.name").startsWith("Linux")) listOf(PlayerEngine.Vlc, PlayerEngine.Mpv) else listOf(PlayerEngine.Vlc)
