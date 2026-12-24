package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.UserSettings
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.LiveTvScreen
import dev.kobbler.app.ui.dashboard.LiveTvTabKey
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeHost
import io.ktor.client.HttpClient
import java.net.URLDecoder
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.todayIn

internal typealias Routes = Map<String, (HttpExchange) -> String>

/** An evening on four channels, one all short shows and one the feed says nothing about. */
internal object LiveTvStub {
    val now = Clock.System.now()
    private val tomorrowEvening = TimeZone.currentSystemDefault().let { tz -> Clock.System.todayIn(tz).plus(DatePeriod(days = 1)).atTime(LocalTime(20, 0)).toInstant(tz) }

    class Programme(val id: String, val title: String, val start: Instant, val end: Instant)

    fun at(id: String, title: String, from: Int, to: Int) = Programme(id, title, now + from.minutes, now + to.minutes)

    fun json(p: Programme, channel: String) =
        """{"id":"${p.id}","channel_id":"$channel","start_time":"${p.start}","end_time":"${p.end}","title":"${p.title}"}"""

    fun channel(id: String, name: String, lcn: Int) = """{"id":"$id","lcn":$lcn,"name":"$name"}"""

    val seven = channel("c1", "Seven", 7)
    val nine = channel("c2", "Nine", 9)

    private val lineup = listOf(
        seven to listOf(
            at("g1", "Morning News", -10, 20), at("g2", "Midday Movie", 20, 120),
            Programme("g5", "Late Film", tomorrowEvening, tomorrowEvening + 2.hours),
        ),
        nine to listOf(at("g3", "Kids Show", -5, 25), at("g4", "Quiz Hour", 25, 85)),
        channel("c3", "Shorts", 22) to listOf(at("s1", "Bluey", -4, 3), at("s2", "Peppa", 3, 10), at("s3", "Pingu", 10, 20), at("s4", "Long Kids", 20, 140)),
        channel("c4", "Silent", 40) to emptyList(),
    )

    fun window(exchange: HttpExchange): ClosedRange<Instant> {
        fun time(name: String, default: Instant) = Regex("$name=([^&]+)").find(exchange.requestURI.rawQuery.orEmpty())?.groupValues?.get(1)
            ?.let { Instant.parse(URLDecoder.decode(it, "UTF-8")) } ?: default
        return time("from", now)..time("to", now + 6.hours)
    }

    fun guide(lineup: List<Pair<String, List<Programme>>>, window: ClosedRange<Instant>) = lineup.joinToString(",", """{"channels":[""", "]}") { (channel, programmes) ->
        val id = channel.substringAfter("\"id\":\"").substringBefore('"')
        val shown = programmes.filter { it.end > window.start && it.start < window.endInclusive }
        """{"channel":$channel,"entries":[${shown.joinToString(",") { json(it, id) }}]}"""
    }

    val routes: Routes = mapOf(
        "/api/v1/admin/livetv/tuners" to { _ -> """{"items":[]}""" },
        "/api/v1/admin/livetv/channels" to { _ -> """{"items":[$seven,$nine],"total":2}""" },
        "/api/v1/admin/livetv/guide" to { exchange -> guide(lineup, window(exchange)) },
        "/api/v1/admin/livetv/on-now" to { _ ->
            """{"generated_at":"$now","groups":[
                {"key":"usual","title":"Your usual","subtitle":"","items":[{"channel":$nine,"guide":${json(at("q1", "The Block", 8, 68), "c2")},"starts_in_minutes":8,"reason":"r"}]}
            ]}"""
        },
        "/api/v1/admin/livetv/recordings" to { _ -> """{"id":"rec1","title":"Late Film","status":"scheduled","items":[],"total":0}""" },
        "/api/v1/admin/livetv/follows" to { exchange ->
            if (exchange.requestMethod == "POST") """{"id":"f1","term":"Peppa","match":"title"}""" else """{"items":[]}"""
        },
        "/api/v1/admin/livetv/follows/airings" to { _ -> """{"items":[]}""" },
    )
}

internal class LiveTvOutcome {
    val watched = mutableListOf<String>()
    val opened = mutableListOf<String>()
}

private val sizes = mapOf(FormFactor.Phone to (400 to 820), FormFactor.Desktop to (1280 to 800), FormFactor.TV to (1280 to 720))

@OptIn(ExperimentalTestApi::class)
internal fun liveTvPage(
    formFactor: FormFactor,
    routes: Routes = LiveTvStub.routes,
    ready: String = "Morning News",
    size: Pair<Int, Int> = sizes.getValue(formFactor),
    body: DesktopComposeUiTest.(LiveTvOutcome, StubServer) -> Unit,
) {
    val (width, height) = size
    val outcome = LiveTvOutcome()
    runUiTest(width = width, height = height) {
        DataCache.clear()
        UserSettings.remove(LiveTvTabKey)
        UserSettings.remove(LastLiveChannelKey)
        StubServer(routes).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            setContent {
                val auth = AuthState(rememberCoroutineScope(), formFactor)
                CompositionLocalProvider(LocalAuthState provides auth) {
                    KobappTheme(formFactor = formFactor) {
                        FocusScopeHost(id = "livetv") {
                            LiveTvScreen(api = api, formFactor = formFactor, onWatch = { outcome.watched += it.id }, onChannelClick = { outcome.opened += it })
                        }
                    }
                }
            }
            waitFor(ready)
            waitForIdle()
            body(outcome, stub)
        }
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.has(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.waitFor(text: String) = waitUntil("'$text' is shown", UiTimeoutMs) { has(text) }

/** The card in the guide, not the stage above it that names the same programme. */
@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.card(title: String) = onAllNodesWithText(title).onLast()

/** The channel the remote is on and the programme it stands on there. */
@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.remoteOn(): Pair<String?, String?>? = onAllNodes(isFocused()).fetchSemanticsNodes()
    .map { it.name() to it.config.getOrNull(SemanticsProperties.StateDescription) }.lastOrNull { it.first != null }

private fun SemanticsNode.name() = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
