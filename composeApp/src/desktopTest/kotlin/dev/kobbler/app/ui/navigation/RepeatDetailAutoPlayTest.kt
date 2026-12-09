package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.FakePlayer
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.fail

/**
 * The TV launcher's Watch Next row opens a title over whatever the app was showing, which is
 * often that same title's page, left there by backing out of its player. The page pushed on
 * top inherited the one beneath it, autoplay intent and all, and the player waited on a start
 * nothing would make.
 */
@OptIn(ExperimentalTestApi::class)
class RepeatDetailAutoPlayTest {

    private class Case(val name: String, val beneath: Destination, val opened: Destination, val mediaId: String)

    private val movie = Destination.MovieDetail("m1", autoPlay = true)
    private val episode = Destination.TvShowDetail("e1", autoPlay = true, isEpisodeId = true)

    private val cases = listOf(
        Case("movie over its page", Destination.MovieDetail("m1"), movie, "m1"),
        Case("movie over its played page", movie, movie, "m1"),
        Case("episode over its page", Destination.TvShowDetail("e1", isEpisodeId = true), episode, "e1"),
        Case("episode over its played page", episode, episode, "e1"),
    )

    @Test
    fun aTitleOpenedOverItsOwnPagePlays() {
        val stuck = mutableListOf<String>()
        for (case in cases) runUiTest(width = 1280, height = 800) {
            DataCache.clear()
            val minted = CopyOnWriteArrayList<String>()
            StubServer(
                mapOf(
                    "/api/v1/admin/movies/m1" to { _ -> """{"id":"m1","title":"Film","year":2020,"runtime":100,"is_in_library":true}""" },
                    "/api/v1/admin/movies/m1/watch-state" to { _ -> """{"watched":false,"position_seconds":1200}""" },
                    "/api/v1/admin/tv/episodes/e1" to { _ -> """{"id":"e1","season_id":"se1","episode_identifier":"E01","episode_sort_order":1,"is_in_library":true}""" },
                    "/api/v1/admin/tv/seasons/se1" to { _ -> """{"id":"se1","show_id":"s1","season_identifier":"S01","season_sort_order":1}""" },
                    "/api/v1/admin/tv/shows/s1" to { _ ->
                        """{"id":"s1","title":"Show","year":2020,"seasons":[{"id":"se1","season_identifier":"S01","season_sort_order":1,"episodes":[""" +
                            """{"id":"e1","episode_identifier":"E01","episode_sort_order":1,"is_in_library":true}]}],""" +
                            """"continue_episode":{"season_idx":0,"episode_idx":0,"episode_id":"e1","position_seconds":1200}}"""
                    },
                    "/api/v1/admin/tv/episodes/e1/watch-state" to { _ -> """{"watched":false,"position_seconds":1200}""" },
                    "/api/v1/admin/playback/sessions" to { ex ->
                        if (ex.requestMethod == "DELETE") "{}" else {
                            val id = "s${minted.size + 1}"
                            minted += id
                            """{"session_id":"$id","direct_url":"/api/v1/admin/stream/$id/play","method":"direct"}"""
                        }
                    },
                ),
            ).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                val player = FakePlayer().also { it.durationMs.value = 6_000_000 }
                val gps = GlobalPlayerState()
                val nav = NavigationState()
                setContent {
                    val auth = AuthState(rememberCoroutineScope(), FormFactor.Desktop)
                    CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                        KobappTheme(formFactor = FormFactor.Desktop) {
                            DesktopScaffold(
                                nav = nav, navConfig = defaultNavConfig, api = api,
                                formFactor = FormFactor.Desktop, player = player, gps = gps,
                            )
                        }
                    }
                }
                runOnIdle { nav.navigate(case.beneath) }
                waitUntil(timeoutMillis = UiTimeoutMs) { minted.isNotEmpty() }
                waitForIdle()
                if (gps.mediaId != null) {
                    runOnIdle { gps.stop(player, api, CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
                    waitForIdle()
                }

                runOnIdle { nav.navigate(case.opened) }
                val played = runCatching {
                    waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == case.mediaId && gps.isFullscreen }
                }.isSuccess
                if (!played) stuck += case.name
            }
        }
        if (stuck.isNotEmpty()) fail("nothing played: ${stuck.joinToString()}")
    }
}
