package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.InMemoryKeyValueStore
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.MenuEntry
import dev.kobbler.app.data.Profile
import dev.kobbler.app.data.defaultMenu
import dev.kobbler.app.data.shows
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.navigation.DesktopScaffold
import dev.kobbler.app.ui.navigation.Destination
import dev.kobbler.app.ui.navigation.NavigationState
import dev.kobbler.app.ui.navigation.navConfigFor
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MenuScreenTest {

    private val start = listOf("movies", "watchlist", "tv", "books").map { MenuEntry(it) }

    private var sent: List<String>? = null

    private fun menu(formFactor: FormFactor, accept: Boolean = true, start: List<MenuEntry> = this.start, test: DesktopComposeUiTest.(AuthState) -> Unit) =
        runUiTest(width = 1280, height = 900) {
            DataCache.clear()
            lateinit var stub: StubServer
            val routes = mapOf<String, (com.sun.net.httpserver.HttpExchange) -> String>(
                "/api/v1/admin/me" to { _ -> """{"user_id":"u1","email":"a@home","role":"admin","menu":${Json.encodeToString(start)}}""" },
                "/api/v1/admin/me/menu" to { _ ->
                    val body = Json.parseToJsonElement(stub.requestBodies.getValue("/api/v1/admin/me/menu")).jsonObject
                    val hidden = body.getValue("hidden").jsonArray.map { it.jsonPrimitive.content }
                    sent = body.getValue("order").jsonArray.map { it.jsonPrimitive.content }
                    val order = sent!!.ifEmpty { start.map { it.id } }
                    """{"menu":${Json.encodeToString(order.map { MenuEntry(it, it in hidden) })}}"""
                },
            )
            stub = StubServer(routes, codes = if (accept) emptyMap() else mapOf("/api/v1/admin/me/menu" to 500))
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            stub.use {
                try {
                    val profile = Profile(id = "p", token = "t", apiUrl = stub.url, role = "admin", menu = start)
                    val store = InMemoryKeyValueStore().apply {
                        putString("kobbler_profiles_v1", Json.encodeToString(listOf(profile)))
                        putString("kobbler_current_profile_id", profile.id)
                    }
                    val auth = AuthState(scope, formFactor, store)
                    val nav = NavigationState().apply {
                        navigate(Destination.Tab.Settings)
                        navigate(Destination.Menu)
                    }
                    setContent {
                        CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                            KobappTheme(formFactor = formFactor) {
                                DesktopScaffold(
                                    nav = nav,
                                    navConfig = navConfigFor(auth.menu),
                                    api = KobblerApi(HttpClient(), stub.url, "token"),
                                    formFactor = formFactor,
                                    player = null,
                                    gps = GlobalPlayerState(),
                                )
                            }
                        }
                    }
                    waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Back to default").fetchSemanticsNodes().isNotEmpty() }
                    test(auth)
                } finally {
                    scope.cancel()
                }
            }
        }

    private fun DesktopComposeUiTest.press(keys: List<Key>) = keys.forEach { key ->
        onRoot().performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun DesktopComposeUiTest.row(title: String) = onNode(hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))

    private fun DesktopComposeUiTest.awaitOrder(auth: AuthState, vararg ids: String) =
        waitUntil("order is ${ids.toList()}", UiTimeoutMs) { auth.menu.map { it.id } == ids.toList() }

    @Test
    fun `ok picks a row up, arrows carry it, and ok or back drops it`() {
        for (drop in listOf(Key.DirectionCenter, Key.Escape)) menu(FormFactor.TV) { auth ->
            row("Movies").performSemanticsAction(SemanticsActions.RequestFocus)
            press(listOf(Key.DirectionCenter, Key.DirectionDown, Key.DirectionDown))
            assertEquals(start, auth.menu, "saved before it was dropped")
            press(listOf(drop))
            awaitOrder(auth, "tv", "watchlist", "books", "movies")
            assertTrue(onAllNodesWithText("Back to default").fetchSemanticsNodes().isNotEmpty(), "dropping left the page")
        }
    }

    @Test
    fun `a row is dragged by its handle`() = menu(FormFactor.Desktop) { auth ->
        val step = row("TV Shows").fetchSemanticsNode().positionInRoot.y - row("Movies").fetchSemanticsNode().positionInRoot.y
        row("Books").performMouseInput {
            moveTo(Offset(28f, height / 2f))
            press()
            repeat(20) { moveBy(Offset(0f, -step / 8)) }
            release()
        }
        awaitOrder(auth, "books", "watchlist", "movies", "tv")
    }

    @Test
    fun `hiding a section takes it out of the rail and back to default returns it`() = menu(FormFactor.TV) { auth ->
        onNode(hasContentDescription("Show Books")).performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { !auth.menu.shows("books") }
        assertTrue(Destination.Tab.Books !in navConfigFor(auth.menu).menuTabs)
        onNodeWithText("Back to default").performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { auth.menu == start }
    }

    @Test
    fun `hiding a section is not ordering the menu`() = menu(FormFactor.TV, start = defaultMenu(isKids = false)) { auth ->
        onNode(hasContentDescription("Show Books")).performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { !auth.menu.shows("books") && sent != null }
        assertEquals(emptyList(), sent)
    }

    @Test
    fun `a save the server refuses puts the menu back and says so`() = menu(FormFactor.TV, accept = false) { auth ->
        onNode(hasContentDescription("Show Books")).performClick()
        waitUntil(timeoutMillis = UiTimeoutMs) { onAllNodesWithText("Could not save your menu.").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(start, auth.menu)
    }
}
