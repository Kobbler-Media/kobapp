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
import kotlin.test.Test

/** The loading screen goes up before the title's page is fetched, and only that page can start it or take it down. */
@OptIn(ExperimentalTestApi::class)
class FailedPageShellTest {

    @Test
    fun aTitleWhosePageFailsDoesNotLoadForever() {
        val titles = listOf(
            Destination.MovieDetail("gone", autoPlay = true),
            Destination.TvShowDetail("gone", autoPlay = true, isEpisodeId = true),
        )
        for (title in titles) runUiTest(width = 1280, height = 800) {
            DataCache.clear()
            StubServer(emptyMap()).use { stub ->
                val api = KobblerApi(HttpClient(), stub.url, "token")
                val gps = GlobalPlayerState()
                val nav = NavigationState()
                setContent {
                    val auth = AuthState(rememberCoroutineScope(), FormFactor.Desktop)
                    CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                        KobappTheme(formFactor = FormFactor.Desktop) {
                            DesktopScaffold(
                                nav = nav, navConfig = defaultNavConfig, api = api,
                                formFactor = FormFactor.Desktop, player = FakePlayer(), gps = gps,
                            )
                        }
                    }
                }
                runOnIdle {
                    gps.beginPreparing(id = "gone", newTitle = "Gone", newSubtitle = null, newPosterUrl = null, newLogoUrl = null, stream = false)
                    nav.navigate(title)
                }
                waitUntil("$title leaves the loading screen", UiTimeoutMs) { !gps.isPreparing && !gps.isFullscreen }
            }
        }
    }
}
