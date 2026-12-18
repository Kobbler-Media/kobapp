package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.WantedAction
import dev.kobbler.app.data.WantedBulkOutcome
import dev.kobbler.app.data.WantedBulkResponse
import dev.kobbler.app.data.WantedItem
import dev.kobbler.app.data.WantedKind
import kotlin.test.Test
import kotlin.test.assertEquals

class WantedBulkReportTest {
    private val film = WantedItem(WantedKind.Movie, "m1", "Heat", "1995", "", "wanted", hasFile = false)
    private val season = WantedItem(WantedKind.TvSeason, "s1", "Dark", "Season 2", "", "downloading", hasFile = false)
    private val book = WantedItem(WantedKind.Book, "b1", "Dune", "Frank Herbert", "", "wanted", hasFile = true)

    private fun response(vararg results: WantedBulkOutcome) = WantedBulkResponse(
        done = results.count { it.outcome == "done" },
        skipped = results.count { it.outcome == "skipped" },
        failed = results.count { it.outcome == "failed" },
        results = results.toList(),
    )

    @Test
    fun `each bulk outcome reads as one line naming the titles that failed`() {
        val cases = listOf(
            Triple(
                WantedAction.Unwant,
                response(WantedBulkOutcome("movie", "m1", "done"), WantedBulkOutcome("book", "b1", "done")),
                WantedBulkReport("Stopped looking for 2 items.", failed = false),
            ),
            Triple(
                WantedAction.Search,
                response(
                    WantedBulkOutcome("movie", "m1", "done"),
                    WantedBulkOutcome("tv_season", "s1", "failed", "Kobload not configured"),
                    WantedBulkOutcome("book", "b1", "failed"),
                ),
                WantedBulkReport("Searching for 1 item. Failed: Dark (Kobload not configured), Dune.", failed = true),
            ),
            Triple(
                WantedAction.Cancel,
                response(WantedBulkOutcome("tv_season", "s1", "done"), WantedBulkOutcome("movie", "m1", "skipped")),
                WantedBulkReport("Cancelled 1 download. 1 had nothing downloading.", failed = false),
            ),
            Triple(
                WantedAction.Unwant,
                response(WantedBulkOutcome("movie", "m1", "skipped"), WantedBulkOutcome("book", "b1", "skipped")),
                WantedBulkReport("2 were already gone.", failed = false),
            ),
        )
        for ((action, result, expected) in cases) {
            assertEquals(expected, wantedBulkReport(action, result, listOf(film, season, book)), "$action $result")
        }
    }
}
