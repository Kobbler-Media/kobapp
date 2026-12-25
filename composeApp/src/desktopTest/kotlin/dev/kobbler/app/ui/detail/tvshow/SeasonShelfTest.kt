package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.Season
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalTestApi::class)
class SeasonShelfTest {

    private val today = LocalDate(2026, 12, 25)
    private val aired = LocalDate(2026, 1, 1)
    private val later = LocalDate(2027, 1, 1)

    private fun season(vararg episodes: Pair<Boolean, LocalDate?>) = Season(
        number = 1,
        episodes = episodes.mapIndexed { i, (here, date) -> Episode(number = i + 1, title = "E", filePath = "/e".takeIf { here }, airDate = date) },
    )

    @Test
    fun `a season counts what has aired, and whatever is here`() {
        val cases = listOf(
            season(true to aired, true to aired) to SeasonShelf(2, 2),
            season(true to aired, false to aired, false to later) to SeasonShelf(1, 2),
            season(true to later, false to later) to SeasonShelf(1, 1),
            season(false to aired) to SeasonShelf(0, 1),
            season(false to later) to SeasonShelf(0, 0),
        )
        for ((season, expected) in cases) assertEquals(expected, season.shelf(today))
    }

    @Test
    fun `tabs say how much of each season is here, unless none of the show is`() {
        val full = season(true to aired, true to aired)
        val part = season(true to aired, false to aired).copy(number = 2)
        val none = season(false to aired).copy(number = 3)
        for (formFactor in FormFactor.entries) runUiTest(width = 960, height = 540) {
            setContent { KobappTheme(formFactor = formFactor) { SeasonTabs(listOf(full, part, none), 0, KobappTheme.accent, formFactor, {}) } }
            for (mark in listOf("All in your library", "1 of 2 in your library", "None in your library")) onNodeWithContentDescription(mark, useUnmergedTree = true).assertExists()
        }
        runUiTest(width = 960, height = 540) {
            setContent { KobappTheme(formFactor = FormFactor.TV) { SeasonTabs(listOf(none), 0, KobappTheme.accent, FormFactor.TV, {}) } }
            assertEquals(0, onAllNodesWithContentDescription("None in your library", useUnmergedTree = true).fetchSemanticsNodes().size)
        }
    }
}
