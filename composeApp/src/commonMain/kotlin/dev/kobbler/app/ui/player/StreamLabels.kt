package dev.kobbler.app.ui.player

import dev.kobbler.app.data.IptvStreamDto

private val Lines = Regex("""\d+[pi]""")

/** Providers write "hd", "FHD", "1080P" or "unknown" as it suits them. */
internal val IptvStreamDto.qualityLabel: String?
    get() = quality?.trim()?.lowercase()?.takeUnless { it.isEmpty() || it == "unknown" }?.let { if (Lines.matches(it)) it else it.uppercase() }

internal fun streamFacts(stream: IptvStreamDto, playing: Boolean): String =
    listOfNotNull("Playing now".takeIf { playing }, stream.qualityLabel, stream.healthScore?.let { "Health $it of 100" }, stream.providerName).joinToString(" · ")
