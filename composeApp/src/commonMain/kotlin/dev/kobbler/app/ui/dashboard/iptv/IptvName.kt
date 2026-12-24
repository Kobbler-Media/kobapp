package dev.kobbler.app.ui.dashboard.iptv

private val Prefix = Regex("""^\s*(?:(?:\[?[A-Z]{2}(?:-[A-Z0-9+]+)?\]?\s*|\[?[A-Z]{3}\]?|4[Kk])[:|]|[A-Z]{2}\s+[-–]\s)\s*""")

/** Small raised letters and dots providers hang on the end: ᴴᴰ, ᴿᴬᵂ, ⱽᴵᴾ, ◉. */
private val Raised = Regex("(?:\\s*(?:[\u1d2c-\u1d6a\u2c7d]+|◉))+\\s*$")

/** An IPTV channel's name without the country and provider wrapped around it. The quality stays: it tells copies apart. */
internal fun iptvName(name: String): String =
    name.replace(Prefix, "").replace(Raised, "").trim().ifEmpty { name.trim() }
