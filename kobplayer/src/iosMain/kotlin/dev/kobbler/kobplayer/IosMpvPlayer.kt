@file:OptIn(ExperimentalForeignApi::class, ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.newSingleThreadContext
import platform.Foundation.NSThread
import platform.UIKit.UIView
import kotlin.coroutines.CoroutineContext

private fun iosOptions(config: PlayerConfig) = listOf(
    "vo" to if (config.audioOnly) "null" else "libmpv",
    "hwdec-codecs" to "all",
    "ao" to "audiounit",
    // FFmpeg's Secure Transport checks servers against the system's trust store.
    "tls-verify" to "yes",
)

/** mpv through kobmpv's libmpv, drawing with its render API into a view of ours. */
internal class IosMpvPlayer private constructor(
    parentContext: CoroutineContext,
    config: PlayerConfig,
    private val client: IosMpvClient,
) : MpvPlayerBase(
    parentContext,
    config,
    client,
    iosOptions(config),
    newSingleThreadContext("kobplayer-mpv"),
    { threadName, body -> NSThread { body() }.also { it.name = threadName }.start() },
), UIKitVideo {

    constructor(parentContext: CoroutineContext, config: PlayerConfig) : this(parentContext, config, IosMpvClient())

    private val renderer = if (config.audioOnly) null else MpvGlRenderer(client.handle)

    init {
        client.beforeClose = { renderer?.free() }
    }

    override val native: NativePlayer get() = NativePlayer.Mpv(client.handle)

    override fun hwdecFor(source: MediaSource.Url) = mpvVideoToolboxHwdec(config.hardwareAcceleration, source.fieldCoded)

    private val _videoOutputReady = MutableStateFlow(config.audioOnly)
    override val videoOutputReady: StateFlow<Boolean> = _videoOutputReady.asStateFlow()

    private var view: UIView? = null

    override fun videoView(): UIView = view ?: (renderer?.let { MpvGlView(it) } ?: UIView()).also {
        view = it
        _videoOutputReady.value = true
    }
}
