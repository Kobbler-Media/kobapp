package dev.kobbler.kobplayer

enum class PlayerEngine(val key: String, val label: String) {
    Vlc("vlc", "VLC 4"),
    Mpv("mpv", "mpv");

    companion object {
        fun fromKey(key: String?): PlayerEngine = entries.firstOrNull { it.key == key } ?: Vlc
    }
}

/** The engines this platform can play through, the default first. */
expect fun playerEngines(): List<PlayerEngine>
