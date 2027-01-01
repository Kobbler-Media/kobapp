package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.sun.net.httpserver.HttpExchange
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.AuthState
import dev.kobbler.app.data.InMemoryKeyValueStore
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.Profile
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.StubServer
import dev.kobbler.kobfocus.FocusScopeStore
import dev.kobbler.kobfocus.LocalFocusScopeStore
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json

/** The whole app on a TV, driven by what a remote sends. */
@OptIn(ExperimentalTestApi::class)
internal fun onTv(routes: Map<String, (HttpExchange) -> String>, test: TvRemote.() -> Unit) = runUiTest(width = ScreenWidth.toInt(), height = 540) {
    DataCache.clear()
    StubServer(routes).use { stub ->
        val nav = NavigationState()
        val store = InMemoryKeyValueStore().apply {
            putString("kobbler_profiles_v1", Json.encodeToString(listOf(Profile(id = "p1", userId = "p1", token = "token", apiUrl = stub.url, name = "Alex"))))
            putString("kobbler_current_profile_id", "p1")
        }
        setContent {
            val scope = rememberCoroutineScope()
            val auth = remember { AuthState(scope, FormFactor.TV, store) }
            CompositionLocalProvider(LocalAuthState provides auth, LocalFocusScopeStore provides FocusScopeStore()) {
                KobappTheme(formFactor = FormFactor.TV) {
                    val api = KobblerApi(HttpClient(), stub.url, "token", canWant = true, isAdmin = true)
                    Box(Modifier.fillMaxSize().background(KobappTheme.colors.bg)) { DesktopScaffold(nav, defaultNavConfig, api, FormFactor.TV, player = null, gps = GlobalPlayerState()) }
                }
            }
        }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        TvRemote(this, nav).test()
    }
}

/** Right of the menu's icons. */
private const val PageFrom = 60f
private const val ScreenWidth = 960f

@OptIn(ExperimentalTestApi::class)
internal class TvRemote(val ui: DesktopComposeUiTest, val nav: NavigationState) {

    fun press(key: Key) {
        val roots = ui.onAllNodes(isRoot())
        roots[roots.fetchSemanticsNodes().lastIndex].performKeyInput { pressKey(key) }
        settle()
    }

    /** Holds OK down until what it holds opens. */
    fun hold() {
        val roots = ui.onAllNodes(isRoot())
        roots[roots.fetchSemanticsNodes().lastIndex].performKeyInput {
            keyDown(Key.Enter)
            advanceEventTime(900)
            keyUp(Key.Enter)
        }
        settle()
    }

    fun layers() = ui.onAllNodes(isRoot()).fetchSemanticsNodes().size

    fun shows(text: String) = ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    fun open(page: TvPage) {
        ui.runOnUiThread { page.open(nav) }
        ui.waitUntil("${page.name}: ${page.ready}", UiTimeoutMs) { settle(100); shows(page.ready) }
        settle(1_500)
    }

    fun settle(millis: Long = 600) {
        ui.mainClock.advanceTimeBy(millis)
        ui.waitForIdle()
    }

    private fun SemanticsNode.words(): List<String> =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            config.getOrNull(SemanticsProperties.EditableText)?.let { listOf("field ${it.text}") }.orEmpty() +
            children.flatMap { it.words() }

    fun focusedNode(): SemanticsNode? = ui.onAllNodes(isFocused()).fetchSemanticsNodes().lastOrNull()

    /** What is under focus, or null with focus nowhere, or on the menu. */
    fun focused(): String? = focusedNode()?.takeIf { it.boundsInRoot.width < ScreenWidth }?.named()

    private fun controls(): List<SemanticsNode> = ui.onAllNodes(hasClickAction() or hasSetTextAction()).fetchSemanticsNodes().filter {
        val at = it.boundsInRoot
        SemanticsProperties.Disabled !in it.config && SemanticsActions.RequestFocus in it.config &&
            at.left >= PageFrom && at.top >= 0f && at.right <= ScreenWidth && at.bottom <= 540f && at.width > 0f
    }

    private fun SemanticsNode.named() = words().filter { it.isNotBlank() }.joinToString(" ") { it.trim() }

    /** Gives focus to the control called [name], from wherever the page has scrolled to. */
    fun goTo(name: String): Boolean = reach(name, Key.DirectionUp) || reach(name, Key.DirectionDown)

    private fun reach(name: String, key: Key): Boolean {
        repeat(40) {
            if (focused() == name) return true
            val node = controls().firstOrNull { it.named() == name }
            if (node != null) {
                ui.runOnUiThread { node.config.getOrNull(SemanticsActions.RequestFocus)?.action?.invoke() }
                settle(200)
                if (focused() == name) return true
            }
            val from = focused() ?: return false
            press(key)
            if (focused() == from) return false
        }
        return false
    }

    /** What is in view, and where each arrow leads from all of it a run of arrows gets to. Null is the menu. */
    class Arrows(val shown: Set<String>, val leads: Map<String, Map<Key, String?>>) {
        /** In view, and no run of arrows gets there. */
        val unreached = shown - leads.keys

        /** No run of arrows gets from here back to the menu. */
        val stuck = run {
            val out = mutableSetOf<String?>(null)
            do { val grew = out.addAll(leads.filterValues { to -> to.values.any { it in out } }.keys) } while (grew)
            leads.keys - out
        }
    }

    fun arrows(): Arrows {
        val shown = controls().map { it.named() }.toSet()
        val start = focused() ?: return Arrows(shown, emptyMap())
        val leads = linkedMapOf<String, MutableMap<Key, String?>>(start to mutableMapOf())
        val cameBy = mutableMapOf<String, Pair<String, Key>>()
        val queue = ArrayDeque(listOf(start))

        // Some controls show only while another has focus, so those are walked to again.
        fun returnTo(name: String): Boolean {
            if (goTo(name)) return true
            val (before, key) = cameBy[name] ?: return false
            if (!returnTo(before)) return false
            press(key)
            return focused() == name
        }
        while (queue.isNotEmpty()) {
            val from = queue.removeFirst()
            for (key in listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionRight, Key.DirectionLeft)) {
                if (!returnTo(from)) break
                press(key)
                val to = focused()
                leads.getValue(from)[key] = to
                if (to == null) press(Key.DirectionRight)
                else if (to in shown && to !in leads) {
                    leads[to] = mutableMapOf()
                    cameBy[to] = from to key
                    queue += to
                }
            }
        }
        return Arrows(shown, leads)
    }
}
