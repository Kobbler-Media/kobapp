@file:OptIn(ExperimentalForeignApi::class, ExperimentalCoroutinesApi::class, DelicateCoroutinesApi::class)

package dev.kobbler.kobplayer

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.withContext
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
internal class IosMpvPlayer(
    parentContext: CoroutineContext,
    config: PlayerConfig,
) : MpvPlayerBase(
    parentContext,
    config,
    iosOptions(config),
    { newSingleThreadContext("kobplayer-mpv") },
    { threadName, body -> NSThread { body() }.also { it.name = threadName }.start() },
), UIKitVideo {

    private var renderer: MpvGlRenderer? = null

    override fun newClient() = IosMpvClient()

    override fun onClientReady(client: MpvClient) {
        if (config.audioOnly) return
        client as IosMpvClient
        val mine = MpvGlRenderer(client.handle)
        client.beforeClose = mine::free
        renderer = mine
    }

    override suspend fun adoptFreshClient(stuck: MpvClient, fresh: MpvClient) = withContext(Dispatchers.Main) {
        renderer?.let { view?.drawWith(it) }
        Unit
    }

    override val native: NativePlayer get() = NativePlayer.Mpv((client as IosMpvClient).handle)

    override fun hwdecFor(source: MediaSource.Url) = mpvVideoToolboxHwdec(config.hardwareAcceleration, source.fieldCoded)

    private val _videoOutputReady = MutableStateFlow(config.audioOnly)
    override val videoOutputReady: StateFlow<Boolean> = _videoOutputReady.asStateFlow()

    private var view: MpvGlView? = null

    override fun videoView(): UIView {
        _videoOutputReady.value = true
        return view ?: renderer?.let { MpvGlView(it) }?.also { view = it } ?: UIView()
    }

    init {
        start()
    }
}
