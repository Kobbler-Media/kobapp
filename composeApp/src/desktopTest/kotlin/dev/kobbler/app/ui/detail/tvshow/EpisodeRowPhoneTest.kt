package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

/** A phone row: the still that plays, what it is called beside it, and one menu at the end. */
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
                            season = season, seasonIdx = 0, columns = 1, accent = accent, artTone = accent, fallbackArt = null, currentEpisodeId = null,
                            api = KobblerApi(HttpClient(), "http://127.0.0.1:1", "token"),
                            watchedOverrides = mutableStateMapOf(), wantOverrides = mutableStateMapOf(),
                            onPlayEpisode = { _, _, _ -> }, onStreamEpisode = { _, _ -> }, onStreamEpisodePick = { _, _ -> },
                        )
                    }
                }
            }
            waitForIdle()
            val still = onNodeWithContentDescription("Play episode 1").getUnclippedBoundsInRoot()
            val menu = onNodeWithContentDescription("Episode 1 options").getUnclippedBoundsInRoot()
            val texts = listOf("Pilot", "E1").map { onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot() }
            assertEquals(texts[0].left, texts[1].left, "the text does not share an edge: $texts")
            assertTrue(texts.all { it.left >= still.right && it.right <= menu.left }, "$texts is not between $still and $menu")
            if (synopsis == null) return@runUiTest
            onAllNodesWithText(synopsis, useUnmergedTree = true).assertCountEquals(0)
            onNodeWithText("Pilot", useUnmergedTree = true).performClick()
            waitForIdle()
            assertTrue(onNodeWithText(synopsis, useUnmergedTree = true).getUnclippedBoundsInRoot().left == texts[0].left, "with no page to open, the words open the description")
        }
    }
}
