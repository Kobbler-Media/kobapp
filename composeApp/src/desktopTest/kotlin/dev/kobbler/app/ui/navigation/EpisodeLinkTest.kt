package dev.kobbler.app.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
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
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.fail

/**
 * A link to one episode — a Watch Next card, a search hit — opened its show's page, which
 * played and offered whichever episode the show was being continued from instead.
 */
@OptIn(ExperimentalTestApi::class)
class EpisodeLinkTest {

    private val show = """{"id":"s1","title":"Show","year":2020,"seasons":[""" +
        """{"id":"se1","season_identifier":"S01","season_sort_order":1,"episodes":[""" +
        """{"id":"e1","title":"Pilot","episode_identifier":"E01","episode_sort_order":1,"is_in_library":true}]},""" +
        """{"id":"se2","season_identifier":"S02","season_sort_order":2,"episodes":[""" +
        """{"id":"e2","title":"Finale","episode_identifier":"E01","episode_sort_order":1,"is_in_library":true}]}],""" +
        """"continue_episode":{"season_idx":0,"episode_idx":0,"episode_id":"e1","position_seconds":1200}}"""

    private class Case(val name: String, val autoPlay: Boolean)

    @Test
    fun anEpisodeLinkOpensThatEpisode() {
        val wrong = mutableListOf<String>()
        for (case in listOf(Case("played", true), Case("shown", false))) runUiTest(width = 1280, height = 800) {
            DataCache.clear()
            val minted = CopyOnWriteArrayList<String>()
            StubServer(
                mapOf(
                    "/api/v1/admin/tv/episodes/e2" to { _ -> """{"id":"e2","season_id":"se2","episode_identifier":"E01","episode_sort_order":1,"is_in_library":true}""" },
                    "/api/v1/admin/tv/seasons/se2" to { _ -> """{"id":"se2","show_id":"s1","season_identifier":"S02","season_sort_order":2}""" },
                    "/api/v1/admin/tv/shows/s1" to { _ -> show },
                    "/api/v1/admin/tv/episodes/e1/watch-state" to { _ -> """{"watched":false,"position_seconds":1200}""" },
                    "/api/v1/admin/tv/episodes/e2/watch-state" to { _ -> """{"watched":false,"position_seconds":0}""" },
                    "/api/v1/admin/playback/sessions" to { ex ->
                        if (ex.requestMethod == "DELETE") "{}" else {
                            val id = "s${minted.size + 1}"
                            minted += ex.requestBody.readBytes().decodeToString()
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
                runOnIdle { nav.navigate(Destination.TvShowDetail("e2", autoPlay = case.autoPlay, isEpisodeId = true)) }
                val ok = runCatching {
                    if (case.autoPlay) waitUntil(timeoutMillis = UiTimeoutMs) { gps.mediaId == "e2" }
                    else waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Finale", substring = true).fetchSemanticsNodes().isNotEmpty() }
                }.isSuccess
                if (!ok) wrong += "${case.name} (playing ${gps.mediaId}, sessions $minted)"
            }
        }
        if (wrong.isNotEmpty()) fail("the linked episode was not the one opened: ${wrong.joinToString()}")
    }
}
