package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.IptvAlwaysOn
import dev.kobbler.app.data.IptvChannel
import dev.kobbler.app.data.IptvSource
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.iptv.IptvActions
import dev.kobbler.app.ui.dashboard.livetv.NoListings
import io.ktor.client.HttpClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** A provider's name for a channel is its filing, not a title. */
@OptIn(ExperimentalTestApi::class)
class IptvNamesTest {

    @AfterTest
    fun forget() = DataCache.clear()

    private fun played(by: IptvActions.() -> Unit): IptvChannel {
        var channel: IptvChannel? = null
        IptvActions(onWatch = { channel = it }, onOpenChannel = {}, onToggleFavourite = {}, onMore = {}).by()
        return channel!!
    }

    private fun ComposeUiTest.count(text: String, part: Boolean = false) = onAllNodesWithText(text, substring = part, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun `everything off the air has live TV's colour`() {
        for (type in listOf("livetv", "iptv", "recording", CatchupType)) assertEquals(Section.LiveTv, playerSection(type), type)
        for (type in listOf("movie", "episode")) assertEquals(Section.Movies, playerSection(type), type)
    }

    @Test
    fun `a channel without listings is named once, by its show or its tidied name`() {
        val cases = mapOf(
            "Law & Order" to played { play(IptvAlwaysOn("Law & Order", null, null, listOf(IptvSource("i4", "24/7 LAW AND ORDER")))) },
            "SKY NEWS" to IptvChannel("i5", "UK: SKY NEWS ᴴᴰ", null, null, null, null),
        )
        for ((name, channel) in cases) for (formFactor in FormFactor.entries) {
            DataCache.clear()
            val landing = CountDownLatch(1)
            StubServer(mapOf("/api/v1/admin/iptv/sessions" to { _ -> landing.await(30, TimeUnit.SECONDS); """{"session_id":"i1","direct_url":"/iptv.ts","source_count":1}""" })).use { stub ->
                runUiTest(width = 960, height = 540) {
                    val state = GlobalPlayerState()
                    val player = FakePlayer()
                    startIptvWatch(channel, player, state, KobblerApi(HttpClient(), stub.url, "token"), CoroutineScope(Dispatchers.Main))
                    setContent { ScenePlayer(Scene.Iptv, state, stub.url, formFactor, player) }
                    waitForIdle()
                    assertEquals(1 to 0, count(name) to count(channel.name, part = true).takeIf { channel.name != name }.let { it ?: 0 }, "${formFactor.name}, loading")

                    landing.countDown()
                    waitUntil(timeoutMillis = UiTimeoutMs) { player.positionReported.value && !state.isPreparing && !state.isStarting }
                    waitForIdle()
                    revealControls(formFactor)
                    assertEquals(1, count(name, part = true), "${formFactor.name}, playing")
                    assertEquals(1, count(NoListings), "${formFactor.name}, no listings")
                }
            }
        }
    }
}
