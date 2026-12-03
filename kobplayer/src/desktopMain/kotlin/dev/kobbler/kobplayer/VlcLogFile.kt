package dev.kobbler.kobplayer

import java.io.FileWriter
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandles
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

// libvlc has no file logger of its own (`--file-logging` is a VLC interface module), and
// a desktop launch throws stderr away. Appends, because every player instance opens it.
internal class VlcLogFile(private val instance: MemorySegment, path: String) {
    private val out = FileWriter(path, true).buffered()
    private val opaque = LogCallback.register(this)

    init {
        LibVlc.logSet.invoke(instance, LogCallback.stub, opaque)
    }

    fun write(level: Int, module: String?, name: String?, message: String) = synchronized(out) {
        out.appendLine("${LocalTime.now()} $module $name ${levelName(level)}: $message")
        out.flush()
    }

    fun close() {
        LibVlc.logUnset.invoke(instance)
        LogCallback.unregister(opaque)
        synchronized(out) { out.close() }
    }

    private fun levelName(level: Int) = when (level) {
        0 -> "debug"
        2 -> "notice"
        3 -> "warning"
        4 -> "error"
        else -> "level$level"
    }
}

@Suppress("unused")
private object LogCallback {
    private val logs = ConcurrentHashMap<Long, VlcLogFile>()
    private val ids = AtomicLong()
    private const val MessageBytes = 4096L

    val stub: MemorySegment = upcall(MethodHandles.lookup(), this, "log", null, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS)

    fun register(log: VlcLogFile): MemorySegment = ids.incrementAndGet().also { logs[it] = log }.let(MemorySegment::ofAddress)

    fun unregister(opaque: MemorySegment) {
        logs.remove(opaque.address())
    }

    // The message comes as a printf format and a va_list, which only C can read: vsnprintf
    // takes both as they came. A va_list parameter arrives as a pointer on every 64-bit ABI
    // libVLC runs on, so it passes on as one.
    private fun log(data: MemorySegment, level: Int, context: MemorySegment, format: MemorySegment, args: MemorySegment) = guarded {
        val log = logs[data.address()] ?: return@guarded
        Arena.ofConfined().use { arena ->
            val message = arena.allocate(MessageBytes)
            LibVlc.vsnprintf.invoke(message, MessageBytes, format, args)
            val module = arena.allocate(ADDRESS)
            val name = arena.allocate(ADDRESS)
            LibVlc.logGetContext.invoke(context, module, MemorySegment.NULL, MemorySegment.NULL)
            LibVlc.logGetObject.invoke(context, name, MemorySegment.NULL, MemorySegment.NULL)
            log.write(level, module.get(ADDRESS, 0).cString(), name.get(ADDRESS, 0).cString(), message.getString(0))
        }
    }
}
