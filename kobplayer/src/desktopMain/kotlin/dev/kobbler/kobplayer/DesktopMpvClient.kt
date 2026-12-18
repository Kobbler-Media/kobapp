package dev.kobbler.kobplayer

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_DOUBLE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.foreign.ValueLayout.JAVA_LONG

/** [MpvClient] over libmpv's C API through java.lang.foreign. */
internal class DesktopMpvClient(val handle: MemorySegment) : MpvClient {

    /** Run before the core goes: mpv requires a render context to be freed first. */
    @Volatile var beforeClose: () -> Unit = {}

    override fun setOption(name: String, value: String) = Arena.ofConfined().use {
        LibMpv.setOptionString.invoke(handle, it.allocateFrom(name), it.allocateFrom(value)) as Int
    }

    override fun initialize() = LibMpv.initialize.invoke(handle) as Int

    override fun command(vararg args: String) = Arena.ofConfined().use { LibMpv.command.invoke(handle, argv(it, args)) as Int }

    override fun commandAsync(replyId: Long, vararg args: String) =
        Arena.ofConfined().use { LibMpv.commandAsync.invoke(handle, replyId, argv(it, args)) as Int }

    private fun argv(arena: Arena, args: Array<out String>): MemorySegment {
        val argv = arena.allocate(ADDRESS, args.size + 1L)
        args.forEachIndexed { i, arg -> argv.setAtIndex(ADDRESS, i.toLong(), arena.allocateFrom(arg)) }
        argv.setAtIndex(ADDRESS, args.size.toLong(), MemorySegment.NULL)
        return argv
    }

    override fun getString(name: String): String? = Arena.ofConfined().use {
        val value = LibMpv.getPropertyString.invoke(handle, it.allocateFrom(name)) as MemorySegment
        value.cString().also { if (value != MemorySegment.NULL) LibMpv.free.invoke(value) }
    }

    private inline fun <T> get(name: String, format: Int, read: (MemorySegment) -> T): T? = Arena.ofConfined().use {
        val out = it.allocate(8)
        if ((LibMpv.getProperty.invoke(handle, it.allocateFrom(name), format, out) as Int) < 0) null else read(out)
    }

    override fun getLong(name: String): Long? = get(name, MpvFormat.INT64) { it.get(JAVA_LONG, 0) }
    override fun getDouble(name: String): Double? = get(name, MpvFormat.DOUBLE) { it.get(JAVA_DOUBLE, 0) }
    override fun getFlag(name: String): Boolean? = get(name, MpvFormat.FLAG) { it.get(JAVA_INT, 0) != 0 }

    override fun setString(name: String, value: String) = Arena.ofConfined().use {
        LibMpv.setPropertyString.invoke(handle, it.allocateFrom(name), it.allocateFrom(value)) as Int
    }

    override fun setLong(name: String, value: Long) = Arena.ofConfined().use {
        LibMpv.setProperty.invoke(handle, it.allocateFrom(name), MpvFormat.INT64, it.allocateFrom(JAVA_LONG, value)) as Int
    }

    override fun setDouble(name: String, value: Double) = Arena.ofConfined().use {
        LibMpv.setProperty.invoke(handle, it.allocateFrom(name), MpvFormat.DOUBLE, it.allocateFrom(JAVA_DOUBLE, value)) as Int
    }

    override fun setFlag(name: String, value: Boolean) = Arena.ofConfined().use {
        LibMpv.setProperty.invoke(handle, it.allocateFrom(name), MpvFormat.FLAG, it.allocateFrom(JAVA_INT, if (value) 1 else 0)) as Int
    }

    override fun observe(name: String, format: Int, id: Long) = Arena.ofConfined().use {
        LibMpv.observeProperty.invoke(handle, id, it.allocateFrom(name), format) as Int
    }

    override fun requestLog(level: String) = Arena.ofConfined().use {
        LibMpv.requestLogMessages.invoke(handle, it.allocateFrom(level)) as Int
    }

    override fun waitEvent(timeoutSeconds: Double): MpvEventData? {
        val event = (LibMpv.waitEvent.invoke(handle, timeoutSeconds) as MemorySegment).reinterpret(EventSize)
        val id = event.get(JAVA_INT, 0)
        if (id == 0) return null
        val data = event.get(ADDRESS, 16)
        val base = MpvEventData(id, event.get(JAVA_INT, 4), event.get(JAVA_LONG, 8))
        return when (id) {
            MpvEventId.PROPERTY_CHANGE -> {
                val property = data.reinterpret(24)
                base.copy(name = property.get(ADDRESS, 0).cString(), value = propertyValue(property.get(JAVA_INT, 8), property.get(ADDRESS, 16)))
            }
            MpvEventId.END_FILE -> {
                val end = data.reinterpret(8)
                val reason = end.get(JAVA_INT, 0)
                val error = if (reason == MpvEndReason.ERROR) (LibMpv.errorString.invoke(end.get(JAVA_INT, 4)) as MemorySegment).cString() else null
                base.copy(reason = reason, value = error)
            }
            MpvEventId.LOG_MESSAGE -> {
                val log = data.reinterpret(32)
                base.copy(name = log.get(ADDRESS, 0).cString(), value = log.get(ADDRESS, 16).cString(), reason = log.get(JAVA_INT, 24))
            }
            else -> base
        }
    }

    private fun propertyValue(format: Int, data: MemorySegment): Any? {
        if (data == MemorySegment.NULL) return null
        val value = data.reinterpret(8)
        return when (format) {
            MpvFormat.INT64 -> value.get(JAVA_LONG, 0)
            MpvFormat.DOUBLE -> value.get(JAVA_DOUBLE, 0)
            MpvFormat.FLAG -> value.get(JAVA_INT, 0) != 0
            MpvFormat.STRING -> value.get(ADDRESS, 0).cString()
            else -> null
        }
    }

    override fun wakeup() {
        LibMpv.wakeup.invoke(handle)
    }

    override fun close() {
        beforeClose()
        LibMpv.terminateDestroy.invoke(handle)
    }

    private companion object {
        const val EventSize = 24L
    }
}
