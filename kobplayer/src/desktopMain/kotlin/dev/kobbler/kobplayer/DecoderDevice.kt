package dev.kobbler.kobplayer

internal data class DecoderDevice(val name: String, val path: String?) {
    // libavcodec's own pick of hwaccel would reach VDPAU, which aborts under frame threading.
    val vlcOptions: List<String> get() = listOf("avcodec-hw=" + if (name == "none") "none" else "vaapi")
}

private val Cpu = DecoderDevice("none", null)

// VLC shows a GPU-decoded picture only by importing it into the UI's GL context ([uiNode]'s GPU).
// A VA-API picture from another GPU fails that, and libavcodec, falling back to the CPU under
// frame threading, then aborts the process: VA-API decodes on the UI's GPU or not at all.
// NVDEC falls back cleanly, so it stays the choice it is asked to be.
internal fun decoderDevice(
    decoding: VideoDecoding,
    uiNode: String?,
    vendorOf: (String) -> String? = ::pciVendor,
): DecoderDevice {
    val node = when (decoding) {
        VideoDecoding.Software -> return Cpu
        VideoDecoding.Auto -> uiNode ?: return Cpu
        is VideoDecoding.Gpu -> decoding.device
    }
    return when {
        // VLC turns NVIDIA's VA-API driver away and decodes there through CUDA instead.
        vendorOf(node) == NvidiaPciVendor -> DecoderDevice("nvdec", null)
        node == uiNode -> DecoderDevice("vaapi_drm", node)
        else -> Cpu
    }
}
