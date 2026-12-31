package dev.kobbler.app.data

/** The range a release's name promises, from the flags kobload sets on it. */
internal fun hdrLabel(flag: (String) -> Boolean): String? {
    val dolbyVision = flag("is_dolby_vision")
    val base = when {
        flag("is_hdr10plus") -> "HDR10+"
        flag("is_hdr10") -> "HDR10"
        flag("is_hlg") -> "HLG"
        flag("is_hdr") && !dolbyVision -> "HDR"
        else -> null
    }
    return listOfNotNull("DV".takeIf { dolbyVision }, base).joinToString(" ").ifEmpty { null }
}
