package dev.kobbler.kobplayer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** An mpv that does what it is told: commands are written down, events are the test's to send. */
private class FakeMpvClient : MpvClient {
    val sent = CopyOnWriteArrayList<String>()
    val options = mutableMapOf<String, String>()
    val properties: MutableMap<String, Any> = Collections.synchronizedMap(mutableMapOf())
    val stuck = CountDownLatch(1)
    @Volatile var wedged = false
    @Volatile var closed = false
    private val events = LinkedBlockingQueue<MpvEventData>()

    fun send(vararg event: MpvEventData) = event.forEach(events::put)
    fun opens() = send(MpvEventData(MpvEventId.START_FILE), MpvEventData(MpvEventId.FILE_LOADED))
    fun plays() = send(MpvEventData(MpvEventId.PLAYBACK_RESTART))
    fun property(name: String, value: Any?) = send(MpvEventData(MpvEventId.PROPERTY_CHANGE, name = name, value = value))

    private fun <T> answer(value: T): T {
        if (wedged) stuck.await()
        return value
    }

    override fun setOption(name: String, value: String) = 0.also { options[name] = value }
    override fun initialize() = 0
    override fun command(vararg args: String) = answer(0).also { sent += args.joinToString(" ") }
    override fun commandAsync(replyId: Long, vararg args: String): Int {
        sent += args.joinToString(" ")
        lastReply = replyId
        return 0
    }
    @Volatile var lastReply = 0L

    override fun getString(name: String) = answer(properties[name] as? String)
    override fun getLong(name: String) = answer(properties[name] as? Long)
    override fun getDouble(name: String) = answer(properties[name] as? Double)
    override fun getFlag(name: String) = answer(properties[name] as? Boolean)
    override fun setString(name: String, value: String) = answer(0)
    override fun setLong(name: String, value: Long) = answer(0)
    override fun setDouble(name: String, value: Double) = answer(0).also { properties[name] = value }
    override fun setFlag(name: String, value: Boolean) = answer(0).also { sent += "$name=$value" }
    override fun observe(name: String, format: Int, id: Long) = 0
    override fun requestLog(level: String) = 0
    override fun waitEvent(timeoutSeconds: Double): MpvEventData? = events.take().takeIf { it.id != Wakeup }
    override fun wakeup() = send(MpvEventData(Wakeup))
    override fun close() {
        closed = true
    }

    private companion object {
        const val Wakeup = -1
    }
}

private class FakeMpvPlayer(scope: CoroutineScope, config: PlayerConfig, val clients: MutableList<FakeMpvClient>) : MpvPlayerBase(
    scope.coroutineContext,
    config,
    emptyList(),
    { Executors.newSingleThreadExecutor { Thread(it).apply { isDaemon = true } }.asCoroutineDispatcher() },
    { name, body -> thread(name = name, isDaemon = true) { body() } },
    wedgedAfterMs = 300,
) {
    init {
        start()
    }

    override fun newClient() = FakeMpvClient().also { clients += it }
    override fun hwdecFor(source: MediaSource.Url) = "no"
    override val native: NativePlayer get() = NativePlayer.None
}

class MpvPlayerBaseTest {

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val clients = CopyOnWriteArrayList<FakeMpvClient>()
    private val mpv get() = clients.last()
    private val film = MediaSource.Url("http://h/film.mkv")

    @AfterTest
    fun tearDown() {
        clients.forEach { it.stuck.countDown() }
        scope.cancel()
    }

    private fun player(config: PlayerConfig = PlayerConfig()) = FakeMpvPlayer(scope, config, clients)

    private suspend fun until(what: String, condition: () -> Boolean) = runCatching {
        withTimeout(5_000) { while (!condition()) delay(10) }
    }.getOrElse { error("$what; sent ${clients.map { it.sent.toList() }}") }

    private suspend fun FakeMpvPlayer.playing(source: MediaSource.Url = film) {
        load(source)
        until("loaded") { mpv.sent.any { "loadfile ${mpvTarget(source)}" in it } }
        mpv.opens()
        mpv.plays()
        state.await("playing") { it == PlayerState.PLAYING }
    }

    private fun seeks(client: FakeMpvClient = mpv) = client.sent.filter { it.startsWith("seek") }

    // mpv refuses a seek until the file is open.
    @Test
    fun aSeekBeforeTheTitleOpensWaitsForIt() = runBlocking {
        val player = player()
        player.load(film)
        player.seekTo(30_000)
        player.seekTo(60_000)
        until("loaded") { mpv.sent.any { "loadfile" in it } }
        delay(100)
        assertEquals(emptyList(), seeks())
        mpv.opens()
        until("the held seek") { seeks().isNotEmpty() }
        delay(100)
        assertEquals(listOf("seek 60.0 absolute"), seeks())
    }

    @Test
    fun aHeldSeekDiesWithItsTitle() = runBlocking {
        val player = player()
        player.load(film)
        player.seekTo(60_000)
        player.load(MediaSource.Url("http://h/next.mkv"))
        until("second load") { mpv.sent.count { "loadfile" in it } == 2 }
        mpv.opens()
        mpv.opens()
        delay(200)
        assertEquals(emptyList(), seeks())
    }

    @Test
    fun aRefusedSeekIsNotAPlaybackError() = runBlocking {
        val player = player()
        player.playing()
        player.seekTo(60_000)
        until("the seek") { seeks().isNotEmpty() }
        mpv.send(MpvEventData(MpvEventId.COMMAND_REPLY, error = -12, replyId = mpv.lastReply))
        delay(200)
        assertEquals(PlayerState.PLAYING, player.state.value)
        assertNull(player.error.value)
    }

    @Test
    fun aRefusedLoadIsAPlaybackError() = runBlocking {
        val player = player()
        player.load(film)
        until("loaded") { mpv.sent.any { "loadfile" in it } }
        mpv.send(MpvEventData(MpvEventId.COMMAND_REPLY, error = -12, replyId = mpv.lastReply))
        player.state.await("the error") { it == PlayerState.ERROR }
        Unit
    }

    @Test
    fun theCacheKeepsToTheReadAhead() {
        player(PlayerConfig(readAhead = ReadAhead(bufferKb = 16 * 1024)))
        assertEquals("16384KiB", mpv.options["demuxer-max-bytes"])
        assertEquals("2048KiB", mpv.options["demuxer-max-back-bytes"])
    }

    @Test
    fun aTitleLoadedIntoAStuckPlayerPlaysOnAFreshOne() = runBlocking {
        val player = player()
        val stalls = Collections.synchronizedList(mutableListOf<PlayerStall>())
        val watching = scope.launch { player.stalls.collect { stalls += it } }
        player.playing()
        val old = mpv
        old.wedged = true
        val next = MediaSource.Url("http://h/next.mkv")
        player.load(next)
        until("a fresh player") { clients.size == 2 }
        assertNotSame(old, mpv)
        until("the title on it") { mpv.sent.any { "loadfile ${next.url}" in it } }
        delay(100)
        assertEquals(1, mpv.sent.count { "loadfile" in it }, "opened more than once")
        mpv.opens()
        mpv.plays()
        player.state.await("playing") { it == PlayerState.PLAYING }
        // The given-up player's events are about nothing on screen.
        old.property("time-pos", 999.0)
        mpv.property("time-pos", 5.0)
        player.currentMs.await("the fresh player's clock") { it == 5_000L }
        until("the stall reported") { stalls.any { it.released == null } }
        old.wedged = false
        old.stuck.countDown()
        until("the old player freed") { old.closed && stalls.any { it.released == true } }
        watching.cancel()
    }

    @Test
    fun aPauseBehindAStuckCallHoldsTheTitleOnAFreshPlayer() = runBlocking {
        val player = player()
        player.playing()
        mpv.property("time-pos", 42.0)
        player.currentMs.await("under way") { it == 42_000L }
        mpv.wedged = true
        player.setPlaybackSpeed(1.5f)
        player.pause()
        until("a fresh player") { clients.size == 2 }
        until("the title picked up") { mpv.sent.any { "loadfile ${film.url}" in it && "start=%4%42.0" in it } }
        until("the pause") { mpv.sent.last() == "pause=true" }
    }

    @Test
    fun aSubtitleDelayIsSentAndSurvivesAFreshPlayer() = runBlocking {
        val player = player()
        player.playing()
        player.setSubtitleDelay(-250)
        until("the delay") { mpv.properties["sub-delay"] == -0.25 }
        mpv.wedged = true
        player.setPlaybackSpeed(1.5f)
        until("a fresh player") { clients.size == 2 }
        until("the delay again") { mpv.properties["sub-delay"] == -0.25 }
    }

    @Test
    fun aClockThatDiesIsAnError() = runBlocking {
        val player = player()
        player.playing()
        val error = withTimeout(20_000) {
            while (player.error.value == null) delay(100)
            player.error.value
        }
        assertTrue(error is PlaybackFroze, "$error")
        assertEquals(PlayerState.ERROR, player.state.value)
    }

    @Test
    fun picturesDroppedAreReported() = runBlocking {
        val player = player()
        val glitches = Collections.synchronizedList(mutableListOf<PlaybackGlitch>())
        scope.launch { player.glitches.collect { glitches += it } }
        mpv.properties += mapOf("video-params/dw" to 1920L, "video-params/dh" to 1080L)
        player.playing()
        val started = System.nanoTime()
        while (glitches.isEmpty() && System.nanoTime() - started < TimeUnit.SECONDS.toNanos(15)) {
            val sec = (System.nanoTime() - started) / 1e9
            mpv.property("time-pos", sec)
            mpv.properties["frame-drop-count"] = (sec * 10).toLong()
            delay(200)
        }
        assertEquals(PlaybackGlitch.Kind.PicturesDropped, glitches.first().kind)
        assertTrue(glitches.first().trail.any { "playing" in it }, "${glitches.first().trail}")
    }

    @Test
    fun aTitleThatDeclaresNoRateIsMeasured() = runBlocking {
        val player = player()
        player.playing()
        mpv.properties["estimated-vf-fps"] = 23.81
        player.contentFrameRate.await("the measured rate") { it == 24f }
        Unit
    }

    private val disc = MediaSource.Url("http://h/disc.iso", startTimeSec = 90, durationHintMs = 5_400_000, disc = DiscStart.Menus)

    private suspend fun FakeMpvPlayer.menuUp() {
        playing(disc)
        mpv.property("disc-menu-active", true)
        discMenu.await("the menu") { it == DiscMenu.Showing }
    }

    @Test
    fun aDiscSaysWhenItsMenuIsUp() = runBlocking {
        val player = player()
        assertEquals(DiscMenu.None, player.discMenu.value)
        player.menuUp()
        mpv.property("disc-menu-active", false)
        player.discMenu.await("the menu gone") { it == DiscMenu.Hidden }
        mpv.property("disc-menu-active", true)
        player.discMenu.await("the menu back") { it == DiscMenu.Showing }
        player.stop()
        assertEquals(DiscMenu.None, player.discMenu.value)
        player.playing(film)
        mpv.property("disc-menu-active", true)
        delay(100)
        assertEquals(DiscMenu.None, player.discMenu.value)
    }

    @Test
    fun aDiscSaysWhenItsTopMenuCanBeCalled() = runBlocking {
        val player = player()
        player.menuUp()
        assertEquals(false, player.discTopMenu.value)
        for (allowed in listOf(true, false)) {
            mpv.property("disc-top-menu", allowed)
            player.discTopMenu.await("the top menu allowed: $allowed") { it == allowed }
        }
    }

    @Test
    fun theTracksADiscPicksAreTheSelectedOnes() = runBlocking {
        val player = player()
        player.menuUp()
        listOf("audio" to 1L, "audio" to 2L, "sub" to 1L).forEachIndexed { i, (type, id) ->
            mpv.properties += mapOf("track-list/$i/type" to type, "track-list/$i/id" to id)
        }
        mpv.properties["track-list/count"] = 3L
        mpv.property("track-list/count", 3L)
        mpv.property("current-tracks/audio/id", 2L)
        mpv.property("current-tracks/sub/id", 1L)
        player.selectedSubtitleTrack.await("the subtitles") { it?.id == "1" }
        assertEquals("2", player.selectedAudioTrack.value?.id)
        mpv.property("current-tracks/sub/id", null)
        player.selectedSubtitleTrack.await("none again") { it == null }
        assertEquals("2", player.selectedAudioTrack.value?.id)
    }

    @Test
    fun aDiscStartsAtItsOwnBeginning() {
        val player = player()
        player.load(disc)
        assertEquals(DiscMenu.Hidden, player.discMenu.value)
        assertEquals(0L to 0L, player.currentMs.value to player.durationMs.value)
    }

    @Test
    fun aDiscsKeysAndMouseReachIt() = runBlocking {
        val player = player()
        player.playing(film)
        player.sendDiscKey(DiscKey.Up)
        player.pointDisc(0.5f, 0.25f, press = true)
        player.menuUp()
        player.sendDiscKey(DiscKey.Select)
        player.pointDisc(0.5f, 0.25f, press = false)
        player.pointDisc(0.5f, 0.25f, press = true)
        until("the click") { mpv.sent.any { "click" in it } }
        assertEquals(
            listOf("discnav select", "discnav mouse-move 0.5 0.25", "discnav mouse-click 0.5 0.25"),
            mpv.sent.filter { "discnav" in it },
        )
    }

    @Test
    fun aDiscsClockCountsOnlyInsideWhatItPlays() = runBlocking {
        val player = player()
        player.playing(disc)
        mpv.property("time-pos", 12.0)
        delay(100)
        assertEquals(0L, player.currentMs.value)
        mpv.property("duration", 5_400.0)
        mpv.property("time-pos", 12.0)
        player.currentMs.await("the film's clock") { it == 12_000L }
        mpv.property("duration", null)
        player.durationMs.await("something without a length") { it == 0L }
        assertEquals(0L, player.currentMs.value)
    }

    @Test
    fun aDiscOnlySeeksInWhatItPlays() = runBlocking {
        val player = player()
        player.menuUp()
        mpv.property("duration", 30.0)
        player.durationMs.await("the menu's length") { it == 30_000L }
        player.seekTo(10_000)
        mpv.property("disc-menu-active", false)
        player.discMenu.await("the film") { it == DiscMenu.Hidden }
        player.seekTo(20_000)
        until("the seek") { seeks().isNotEmpty() }
        assertEquals(listOf("seek 20.0 absolute"), seeks())
    }

    @Test
    fun aStillIsNoEndAndADiscsEndIs() = runBlocking {
        val player = player()
        player.menuUp()
        mpv.property("duration", 30.0)
        mpv.property("eof-reached", true)
        delay(FROZEN_DEAD_MS + 1_000)
        assertEquals(PlayerState.PLAYING, player.state.value)
        assertNull(player.error.value)
        mpv.send(MpvEventData(MpvEventId.END_FILE, reason = MpvEndReason.EOF))
        player.state.await("the end") { it == PlayerState.FINISHED }
        player.play()
        until("the disc again") { mpv.sent.count { "loadfile" in it } == 2 }
    }

    @Test
    fun aDiscStartsOverOnAFreshPlayer() = runBlocking {
        val player = player()
        player.menuUp()
        mpv.wedged = true
        player.setPlaybackSpeed(1.5f)
        until("a fresh player") { clients.size == 2 }
        until("the disc on it") { mpv.sent.any { "loadfile bd://menu/" in it } }
        assertTrue(mpv.sent.none { "start=" in it }, "${mpv.sent}")
        assertEquals(DiscMenu.Hidden, player.discMenu.value)
    }

    @Test
    fun releasingClosesTheClient() = runBlocking {
        val player = player()
        player.playing()
        player.release()
        until("closed") { mpv.closed }
    }
}
