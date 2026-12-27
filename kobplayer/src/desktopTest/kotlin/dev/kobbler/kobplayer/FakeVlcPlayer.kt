package dev.kobbler.kobplayer

import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

/** A libVLC that does nothing by itself: commands are written down, its state is the test's to set. */
internal class FakeVlcBinding : VlcBinding {
    val pauses = CopyOnWriteArrayList<Boolean>()
    @Volatile override var inputState = VlcInputState.Idle
    override val timeUs = 0L
    override fun play() {}
    override fun setPause(paused: Boolean) {
        pauses += paused
    }
    override fun stop() {
        inputState = VlcInputState.Stopped
    }
    override fun setTime(us: Long, fast: Boolean) {}
    override fun setRate(rate: Float) {}
    override fun setSubtitleDelay(us: Long) {}
    override fun tracks(type: VlcTrackType) = emptyList<TrackInfo>()
    override fun selectedTrackId(type: VlcTrackType): String? = null
    override fun selectTrack(type: VlcTrackType, id: String) {}
    override fun deselect(type: VlcTrackType) {}
    override fun chapters() = emptyList<Chapter>()
    override fun setChapter(index: Int) {}
    override fun menuShowing() = false
    override fun topMenuCallable() = false
    override fun navigate(mode: Int) {}
    override fun setTitle(index: Int) {}
    override fun sleep(ms: Long) = Thread.sleep(ms)
}

/** Lets another thread in once, right after the next read or right before the next write. */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
internal class Interruptible<T>(private val flow: MutableStateFlow<T>) : MutableStateFlow<T> by flow {
    @Volatile var afterRead: (() -> Unit)? = null
    @Volatile var beforeWrite: (() -> Unit)? = null

    override var value: T
        get() = flow.value.also { afterRead?.let { interrupt -> afterRead = null; interrupt() } }
        set(value) {
            beforeWrite?.let { interrupt -> beforeWrite = null; interrupt() }
            flow.value = value
        }
}

/** The common VLC state machine over a [FakeVlcBinding], its events the test's to send. */
internal class FakeVlcPlayer(
    context: CoroutineContext,
    val states: Interruptible<PlayerState> = Interruptible(MutableStateFlow(PlayerState.IDLE)),
    val pausables: Interruptible<Boolean> = Interruptible(MutableStateFlow(false)),
) : VlcPlayer<FakeVlcBinding>(context, PlayerConfig(), states, pausables) {
    val vlc = FakeVlcBinding()

    override fun newEngine(): CommandLane.Engine<FakeVlcBinding> {
        val thread = Executors.newSingleThreadExecutor { Thread(it).apply { isDaemon = true } }
        return CommandLane.Engine(vlc, thread.asCoroutineDispatcher()) { thread.shutdown() }
    }

    override fun FakeVlcBinding.startTitle(source: MediaSource.Url) {
        inputState = VlcInputState.Opening
    }

    fun opening() = onOpening()
    fun canPause() = onPausable(true)
    fun buffering(fraction: Float) = onBuffering(fraction)
    fun picture() = onPictureShown()
    fun position(ms: Long) = onPosition(ms * 1_000)
    fun playing() {
        vlc.inputState = VlcInputState.Playing
        onPlaying()
    }

    /** Every command given so far has run. */
    fun settle() {
        val ran = CountDownLatch(1)
        vlc { ran.countDown() }
        check(ran.await(5, TimeUnit.SECONDS)) { "the lane is stuck" }
    }

    override val native: NativePlayer get() = error("nothing native")
    override fun updateVideoSize() {}
    override fun setNormalizationGain(gain: Float) {}
    override fun setVolume(volume: Float) {}
    override fun setMuted(muted: Boolean) {}
    override fun setPreloading(preloading: Boolean) {
        isPreloading.value = preloading
    }
    override suspend fun takeScreenshot(path: String) {}
    override fun release() = lane.close()
}
