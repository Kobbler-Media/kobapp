package dev.kobbler.kobplayer

import dev.kobbler.mpv.Mpv

internal class AndroidMpvClient(val mpv: Mpv) : MpvClient {
    override fun setOption(name: String, value: String) = mpv.setOption(name, value)
    override fun initialize() = mpv.initialize()
    override fun command(vararg args: String) = mpv.command(*args)
    override fun commandAsync(replyId: Long, vararg args: String) = mpv.commandAsync(replyId, *args)
    override fun getString(name: String): String? = mpv.getString(name)
    override fun getLong(name: String): Long? = mpv.getLong(name)
    override fun getDouble(name: String): Double? = mpv.getDouble(name)
    override fun getFlag(name: String): Boolean? = mpv.getFlag(name)
    override fun setString(name: String, value: String) = mpv.setString(name, value)
    override fun setLong(name: String, value: Long) = mpv.setLong(name, value)
    override fun setDouble(name: String, value: Double) = mpv.setDouble(name, value)
    override fun setFlag(name: String, value: Boolean) = mpv.setFlag(name, value)
    override fun observe(name: String, format: Int, id: Long) = mpv.observe(name, format, id)
    override fun requestLog(level: String) = mpv.requestLog(level)
    override fun wakeup() = mpv.wakeup()
    override fun close() = mpv.close()

    override fun waitEvent(timeoutSeconds: Double): MpvEventData? =
        mpv.waitEvent(timeoutSeconds)?.let { MpvEventData(it.id, it.error, it.replyId, it.name, it.value, it.reason) }
}
