package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.auth.signedIn
import dev.kobbler.app.ui.detail.tvshow.press
import io.ktor.client.HttpClient
import kotlin.test.Test

/** A value edited in its row hands focus back to that row once saved. */
@OptIn(ExperimentalTestApi::class)
class InlineEditFocusTest {

    private val rows = listOf<Pair<String, @Composable (String) -> Unit>>(
        "Display name" to { url -> ProfileScreen(api = KobblerApi(HttpClient(), url, "me"), onBack = {}, formFactor = FormFactor.TV) },
        "Preferred TTS voice" to { url -> SettingsScreen(serverUrl = url, onLogout = {}, formFactor = FormFactor.TV) },
    )

    private val saves = listOf<Pair<String, DesktopComposeUiTest.() -> Unit>>(
        "OK in the field" to { press(Key.Enter) },
        "the Save button" to {
            onNodeWithText("Save").requestFocus()
            press(Key.Enter)
        },
    )

    @Test
    fun `saving puts focus on the row`() {
        for ((title, screen) in rows) for ((how, save) in saves) signedIn("admin") { auth, stub ->
            runUiTest(width = 1280, height = 900) {
                setContent {
                    CompositionLocalProvider(LocalAuthState provides auth) {
                        KobappTheme(formFactor = FormFactor.TV) { screen(stub.url) }
                    }
                }
                waitForIdle()
                onNodeWithText(title).performScrollTo().requestFocus()
                press(Key.Enter)
                onNode(hasSetTextAction() and isFocused()).performTextReplacement("Alloy")
                save()
                onNode(isFocused() and hasText(title)).assertExists("$title lost focus after $how")
            }
        }
    }
}
