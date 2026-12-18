@file:OptIn(ExperimentalForeignApi::class)

package dev.kobbler.kobplayer

import cnames.structs.mpv_handle
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import libmpv.*

internal class IosMpvClient : MpvClient {
    val handle: CPointer<mpv_handle> = mpv_create() ?: error("mpv did not start")

    /** Called on the call thread before the core goes: what renders through mpv must let go first. */
    var beforeClose: () -> Unit = {}

    override fun setOption(name: String, value: String) = mpv_set_option_string(handle, name, value)

    override fun initialize() = mpv_initialize(handle)

    override fun command(vararg args: String) = memScoped { mpv_command(handle, argv(args)) }

    override fun commandAsync(replyId: Long, vararg args: String) =
        memScoped { mpv_command_async(handle, replyId.convert(), argv(args)) }

    override fun getString(name: String): String? {
        val value = mpv_get_property_string(handle, name) ?: return null
        return value.toKString().also { mpv_free(value) }
    }

    override fun getLong(name: String): Long? = memScoped {
        val value = alloc<LongVar>()
        if (mpv_get_property(handle, name, MPV_FORMAT_INT64, value.ptr) < 0) null else value.value
    }

    override fun getDouble(name: String): Double? = memScoped {
        val value = alloc<DoubleVar>()
        if (mpv_get_property(handle, name, MPV_FORMAT_DOUBLE, value.ptr) < 0) null else value.value
    }

    override fun getFlag(name: String): Boolean? = memScoped {
        val value = alloc<IntVar>()
        if (mpv_get_property(handle, name, MPV_FORMAT_FLAG, value.ptr) < 0) null else value.value != 0
    }

    override fun setString(name: String, value: String) = mpv_set_property_string(handle, name, value)

    override fun setLong(name: String, value: Long) = memScoped {
        mpv_set_property(handle, name, MPV_FORMAT_INT64, alloc<LongVar> { this.value = value }.ptr)
    }

    override fun setDouble(name: String, value: Double) = memScoped {
        mpv_set_property(handle, name, MPV_FORMAT_DOUBLE, alloc<DoubleVar> { this.value = value }.ptr)
    }

    override fun setFlag(name: String, value: Boolean) = memScoped {
        mpv_set_property(handle, name, MPV_FORMAT_FLAG, alloc<IntVar> { this.value = if (value) 1 else 0 }.ptr)
    }

    override fun observe(name: String, format: Int, id: Long) =
        mpv_observe_property(handle, id.convert(), name, format.convert())

    override fun requestLog(level: String) = mpv_request_log_messages(handle, level)

    override fun wakeup() = mpv_wakeup(handle)

    override fun close() {
        beforeClose()
        mpv_terminate_destroy(handle)
    }

    override fun waitEvent(timeoutSeconds: Double): MpvEventData? {
        val event = mpv_wait_event(handle, timeoutSeconds)?.pointed ?: return null
        val id = event.event_id.convert<Int>()
        if (id == MPV_EVENT_NONE.convert<Int>()) return null
        val data = event.data
        val base = MpvEventData(id, event.error, event.reply_userdata.convert())
        return when (id) {
            MpvEventId.PROPERTY_CHANGE -> data?.reinterpret<mpv_event_property>()?.pointed?.let { property ->
                base.copy(name = property.name?.toKString(), value = valueOf(property.format.convert(), property.data))
            }
            MpvEventId.END_FILE -> data?.reinterpret<mpv_event_end_file>()?.pointed?.let { end ->
                val reason = end.reason.convert<Int>()
                base.copy(reason = reason, value = if (reason == MpvEndReason.ERROR) mpv_error_string(end.error)?.toKString() else null)
            }
            MpvEventId.LOG_MESSAGE -> data?.reinterpret<mpv_event_log_message>()?.pointed?.let { log ->
                base.copy(name = log.prefix?.toKString(), value = log.text?.toKString(), reason = log.log_level.convert())
            }
            else -> null
        } ?: base
    }

    private fun valueOf(format: Int, data: COpaquePointer?): Any? = data?.let {
        when (format) {
            MpvFormat.STRING -> it.reinterpret<CPointerVar<ByteVar>>().pointed.value?.toKString()
            MpvFormat.FLAG -> it.reinterpret<IntVar>().pointed.value != 0
            MpvFormat.INT64 -> it.reinterpret<LongVar>().pointed.value
            MpvFormat.DOUBLE -> it.reinterpret<DoubleVar>().pointed.value
            else -> null
        }
    }

    private fun MemScope.argv(args: Array<out String>) = allocArrayOf(args.map { it.cstr.ptr } + null)
}
