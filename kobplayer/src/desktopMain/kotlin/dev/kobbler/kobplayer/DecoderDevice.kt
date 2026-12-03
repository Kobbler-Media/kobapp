package dev.kobbler.kobplayer

internal data class DecoderDevice(val name: String, val path: String?)

// VLC blends subpictures onto the decoder's own picture, and a hardware decoder's picture
// is an opaque GPU surface: the blend fails and the subtitles silently vanish. So the GPU
// only decodes when VLC has no subtitles to draw — the app's own overlay is unaffected.
internal fun decoderDevice(
    source: MediaSource.Url,
    decoding: VideoDecoding,
    vendorOf: (String) -> String? = ::pciVendor,
): DecoderDevice = when {
    decoding == VideoDecoding.Software || source.subtitleOrdinal != null -> DecoderDevice("none", null)
    // VLC turns NVIDIA's VA-API driver away and decodes there through CUDA instead.
    decoding is VideoDecoding.Gpu && vendorOf(decoding.device) == NvidiaPciVendor -> DecoderDevice("nvdec", null)
    decoding is VideoDecoding.Gpu -> DecoderDevice("vaapi_drm", decoding.device)
    else -> DecoderDevice("any", null)
}
