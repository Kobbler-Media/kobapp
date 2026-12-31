package dev.kobbler.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.auth.HouseholdProfilesDialog
import dev.kobbler.app.ui.auth.signedIn
import dev.kobbler.app.ui.dashboard.DiscoverListBrowse
import dev.kobbler.app.ui.dashboard.DiscoverListFilters
import dev.kobbler.app.ui.dashboard.ProfilePinDialog
import dev.kobbler.app.ui.dashboard.ProfilePinMode
import dev.kobbler.app.ui.detail.KidsAccessDialog
import dev.kobbler.app.ui.detail.KidsAccessState
import dev.kobbler.app.ui.detail.MyRatingDialog
import dev.kobbler.app.ui.detail.MyRatingState
import dev.kobbler.app.ui.detail.RewatchDialog
import dev.kobbler.app.ui.detail.ToastState
import dev.kobbler.app.ui.detail.WantShowDialog
import dev.kobbler.app.ui.detail.tvshow.press
import dev.kobbler.app.platform.PlaybackProtocol
import dev.kobbler.app.platform.PlaybackTarget
import dev.kobbler.app.platform.PlaybackTargetKind
import dev.kobbler.app.ui.player.CastControllerDialog
import dev.kobbler.app.ui.player.CastPickerDialog
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A dialog is a window of its own: it opens on its current choice, and the arrows walk it from there. */
@OptIn(ExperimentalTestApi::class)
class DialogFocusTest {

    private class Case(
        val name: String,
        val opensOn: SemanticsMatcher,
        val key: Key,
        val leadsTo: SemanticsMatcher,
        val open: DesktopComposeUiTest.() -> Unit = {},
        val content: @Composable () -> Unit,
    )

    private val cases = listOf(
        Case("kids", hasText("Always show"), Key.DirectionDown, hasText("Never show")) {
            val scope = rememberCoroutineScope()
            KidsAccessDialog(
                remember { KidsAccessState(true, true, "R", ToastState(), scope, {}, { true }).apply { picking = true } },
                Color.Red,
            )
        },
        Case("want", hasText("New episodes"), Key.DirectionDown, hasText("Gaps only")) { WantShow("new_only") },
        Case("want nothing yet", hasText("All episodes"), Key.DirectionDown, hasText("New episodes")) { WantShow("none") },
        Case("rewatch", hasText("Start over"), Key.DirectionLeft, hasText("Cancel")) {
            RewatchDialog("Show", Color.Red, onDismiss = {}, onConfirm = {})
        },
        Case("genre", hasText("Genre 30"), Key.DirectionUp, hasText("Genre 29"), open = { onNodeWithText("Genre 30").performClick() }) {
            Filters(TitleFilter(genre = "Genre 30"))
        },
        Case("set pin", hasSetTextAction(), Key.DirectionDown, hasText("Cancel")) {
            ProfilePinDialog(ProfilePinMode.Set, Color.Red, onDismiss = {}, onConfirm = {})
        },
        Case("clear pin", hasText("Cancel"), Key.DirectionRight, hasText("Remove")) {
            ProfilePinDialog(ProfilePinMode.Clear, Color.Red, onDismiss = {}, onConfirm = {})
        },
        Case("cast to", hasText("TV one"), Key.DirectionDown, hasText("TV two")) {
            CastPickerDialog(listOf("one", "two").map { PlaybackTarget(it, "TV $it", PlaybackTargetKind.Tv, PlaybackProtocol.GoogleCast) }, onPick = {}, onDismiss = {})
        },
        Case("casting", hasText("Close"), Key.DirectionRight, hasText("Stop casting")) {
            CastControllerDialog("TV", session = null, posterUrl = null, backdropUrl = null, onPlayPause = null, onStop = {}, onDismiss = {})
        },
        Case("confirm", hasText("Cancel"), Key.DirectionRight, hasText("Delete")) {
            ConfirmDialog("Delete it?", "It goes.", "Delete", danger = true, onConfirm = {}, onDismiss = {})
        },
    )

    @Composable
    private fun Filters(filter: TitleFilter) {
        val genres = (1..40).joinToString(",") { "\"Genre $it\"" }
        val browse = remember {
            DiscoverListBrowse(filter).apply {
                StubServer(mapOf("/api/v1/admin/discover/new/filters" to { _ -> """{"genres":[$genres]}""" })).use { stub ->
                    runBlocking { loadChoices(KobblerApi(HttpClient(), stub.url, "t")) }
                }
            }
        }
        DiscoverListFilters(browse, KobblerApi(HttpClient(), "http://127.0.0.1:1", "t"), Color.Red, onAddToHome = null)
    }

    @Composable
    private fun WantShow(mode: String) =
        WantShowDialog(mode, Color.Red, onDismiss = {}, onPickMode = {}, onWantMissingOnce = {})

    private fun DesktopComposeUiTest.walk(case: Case, formFactor: FormFactor) {
        setContent { KobappTheme(formFactor = formFactor) { case.content() } }
        case.open(this)
        mainClock.advanceTimeBy(400)
        waitForIdle()
        assertOn(case.opensOn, "$formFactor ${case.name}: not opened on its choice")
        press(case.key)
        assertOn(case.leadsTo, "$formFactor ${case.name}: the arrow went nowhere")
    }

    // The page under the dialog keeps a focus of its own.
    private fun DesktopComposeUiTest.assertOn(what: SemanticsMatcher, message: String) {
        val focused = onAllNodes(isFocused()).fetchSemanticsNodes().lastOrNull()
        assertTrue(focused != null && what.matches(focused), message)
    }

    private val steered = listOf(FormFactor.TV, FormFactor.Desktop)

    @Test
    fun `every dialog opens on its choice and answers the arrows`() {
        for (formFactor in steered) for (case in cases) runUiTest(width = 960, height = 720) { walk(case, formFactor) }
    }

    @Test
    fun `the ring around the first and last choice is drawn whole`() {
        for (formFactor in steered) runUiTest(width = 960, height = 720) {
            setContent {
                KobappTheme(formFactor = formFactor) { Filters(TitleFilter()) }
            }
            onNodeWithText("All time").performClick()
            waitForIdle()
            val list = onNode(hasScrollAction() and hasAnyDescendant(hasText("Past year"))).getUnclippedBoundsInRoot()
            val first = onNode(hasText("All time") and hasAnyAncestor(hasScrollAction())).getUnclippedBoundsInRoot()
            val last = onNodeWithText("Past year").getUnclippedBoundsInRoot()
            assertTrue(first.top - list.top >= FocusRingRoom && list.bottom - last.bottom >= FocusRingRoom, "$formFactor: the list cuts it off")
        }
    }

    @Test
    fun `the rating opens on the stars given before`() {
        for (formFactor in steered) StubServer(mapOf("/api/v1/admin/movies/m1/watch-state" to { _ -> """{"rating":3}""" })).use { stub ->
            val case = Case("rating", hasContentDescription("3 stars"), Key.DirectionRight, hasContentDescription("4 stars")) {
                val scope = rememberCoroutineScope()
                MyRatingDialog(
                    remember {
                        MyRatingState(KobblerApi(HttpClient(), stub.url, "t"), RatedKind.Movie, "m1", ToastState(), scope).apply {
                            runBlocking { load() }
                            picking = true
                        }
                    },
                    "Heat", Color.Red,
                )
            }
            runUiTest(width = 960, height = 720) { walk(case, formFactor) }
        }
    }

    @Test
    fun `household profiles are ticked with the arrows and OK once they load`() {
        for (formFactor in steered) signedIn("admin") { auth, _ ->
            runUiTest(width = 960, height = 720) {
                setContent { KobappTheme(formFactor = formFactor) { HouseholdProfilesDialog(auth, onDismiss = {}, onAdded = {}) } }
                waitUntil("$formFactor: the first person", UiTimeoutMs) {
                    onAllNodes(isFocused() and hasText("mum@home")).fetchSemanticsNodes().isNotEmpty()
                }
                press(Key.DirectionDown)
                onNode(isFocused() and hasText("kid@home")).assertExists()
                press(Key.Enter)
                onNodeWithText("Add 1 profile").assertExists()
            }
        }
    }

    @Test
    fun `back closes a dialog once`() = runUiTest {
        var dismissed = 0
        setContent { KobappTheme { ConfirmDialog("Delete it?", "It goes.", "Delete", danger = true, onConfirm = {}, onDismiss = { dismissed++ }) } }
        waitForIdle()
        press(Key.Escape)
        assertEquals(1, dismissed)
    }
}
