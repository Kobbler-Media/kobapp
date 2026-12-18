package dev.kobbler.kobplayer

/** One libmpv player through mpv's client API (mpv/client.h), as each platform binds it. Negative returns are mpv errors. */
internal interface MpvClient {
    fun setOption(name: String, value: String): Int
    fun initialize(): Int
    fun command(vararg args: String): Int
    /** Answered by an [MpvEventData] of [MpvEventId.COMMAND_REPLY] carrying [replyId], which must not be 0. */
    fun commandAsync(replyId: Long, vararg args: String): Int
    fun getString(name: String): String?
    fun getLong(name: String): Long?
    fun getDouble(name: String): Double?
    fun getFlag(name: String): Boolean?
    fun setString(name: String, value: String): Int
    fun setLong(name: String, value: Long): Int
    fun setDouble(name: String, value: Double): Int
    fun setFlag(name: String, value: Boolean): Int
    fun observe(name: String, format: Int, id: Long): Int
    fun requestLog(level: String): Int
    /** The next event, or null once [timeoutSeconds] pass without one or on [wakeup]. One thread at a time. */
    fun waitEvent(timeoutSeconds: Double): MpvEventData?
    fun wakeup()
    fun close()
}

/**
 * An mpv_event: a property change's [name] and [value] (Long, Double, Boolean or String by its
 * observed format), an ended file's error text in [value], or a log line's prefix and text;
 * [reason] is an ended file's mpv_end_file_reason or a log line's level.
 */
internal data class MpvEventData(
    val id: Int,
    val error: Int = 0,
    val replyId: Long = 0,
    val name: String? = null,
    val value: Any? = null,
    val reason: Int = 0,
)

internal object MpvFormat {
    const val STRING = 1
    const val FLAG = 3
    const val INT64 = 4
    const val DOUBLE = 5
}

internal object MpvEventId {
    const val SHUTDOWN = 1
    const val LOG_MESSAGE = 2
    const val COMMAND_REPLY = 5
    const val START_FILE = 6
    const val END_FILE = 7
    const val FILE_LOADED = 8
    const val VIDEO_RECONFIG = 17
    const val PLAYBACK_RESTART = 21
    const val PROPERTY_CHANGE = 22
}

internal object MpvEndReason {
    const val EOF = 0
    const val ERROR = 4
}

internal object MpvLogLevel {
    const val ERROR = 20
    const val WARN = 30
    const val INFO = 40
}
