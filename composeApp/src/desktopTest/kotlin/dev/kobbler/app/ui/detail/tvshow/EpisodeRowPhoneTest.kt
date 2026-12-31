package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A phone row: the still, everything there is to read beside it, and the buttons down the side. */
@OptIn(ExperimentalTestApi::class)
class EpisodeRowPhoneTest {

    @Test
    fun `the text stands beside the still and the buttons beside the text`() {
        for (synopsis in listOf("A synopsis long enough to wrap. ".repeat(8).trim(), null)) runUiTest(width = 412, height = 900) {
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
            val still = onNodeWithContentDescription("Streams from the internet", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(still.left <= 8.dp, "the still is set in from the page's edge: $still")
            val texts = listOfNotNull("Pilot", "E1", synopsis).map { onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot() }
            assertEquals(1, texts.map { it.left }.distinct().size, "the text does not share an edge: $texts")
            assertTrue(texts.first().left >= 104.dp, "the text is not beside the still: $texts")
            for (label in listOf("Want episode", "Stream options", "Mark watched")) {
                val button = onNodeWithContentDescription(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertTrue(texts.all { it.right <= button.left }, "$label at $button is not beside the text at $texts")
            }
        }
    }
}
