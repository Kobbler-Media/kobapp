package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpRect
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertTrue

/** A phone row's buttons share a line with its text rather than taking an empty one below it. */
@OptIn(ExperimentalTestApi::class)
class EpisodeRowPhoneTest {

    private val prose = "A synopsis long enough to wrap. ".repeat(8).trim()

    private fun row(synopsis: String?, check: (text: DpRect, button: DpRect, title: DpRect) -> Unit) = runUiTest(width = 412, height = 900) {
        val season = Season(number = 1, episodes = listOf(Episode(id = "e1", number = 1, title = "Pilot", synopsis = synopsis)))
        setContent {
            KobappTheme(formFactor = FormFactor.Phone) {
                val accent = KobappTheme.colors.textHi
                LazyColumn {
                    episodeList(
                        season = season, seasonIdx = 0, accent = accent, artTone = accent, currentEpisodeId = null,
                        api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                        watchedOverrides = mutableStateMapOf(), wantOverrides = mutableStateMapOf(),
                        onPlayEpisode = { _, _, _ -> }, onStreamEpisode = { _, _ -> }, onStreamEpisodePick = { _, _ -> },
                    )
                }
            }
        }
        waitForIdle()
        check(
            onNodeWithText(synopsis ?: "E01", useUnmergedTree = true).getUnclippedBoundsInRoot(),
            onNodeWithContentDescription(if (synopsis == null) "Mark watched" else "Want episode", useUnmergedTree = true).getUnclippedBoundsInRoot(),
            onNodeWithText("Pilot", useUnmergedTree = true).getUnclippedBoundsInRoot(),
        )
    }

    @Test
    fun `the buttons sit beside the synopsis`() = row(prose) { text, button, _ ->
        assertTrue(button.top < text.bottom && button.bottom > text.top, "buttons at $button are not level with the synopsis at $text")
        assertTrue(text.right <= button.left, "the synopsis at $text runs under the buttons at $button")
    }

    @Test
    fun `with no synopsis the buttons sit under the title, beside the still`() = row(null) { text, button, title ->
        assertTrue(button.top - text.bottom < button.bottom - button.top, "buttons at $button are far below the text at $text")
        assertTrue(button.left >= title.left, "buttons at $button run under the still, left of the title at $title")
    }
}
