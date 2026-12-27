package dev.kobbler.app.ui.player

import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals

class FollowingEpisodeTest {

    private val today = LocalDate(2026, 12, 27)
    private fun day(offset: Int) = today.plus(offset, DateTimeUnit.DAY)

    private data class Case(val name: String, val playing: LocalDate?, val next: Episode, val offered: Boolean)

    private fun next(airs: LocalDate?, file: String? = null, onDisk: Boolean = false) =
        Episode(id = "e2", number = 2, title = "Two", airDate = airs, filePath = file, copyOnDisk = onDisk)

    @Test
    fun `what follows is offered only once it can be played`() = listOf(
        Case("aired", day(-14), next(day(-7)), true),
        Case("airs today", day(-7), next(today), true),
        Case("airs tomorrow", day(-6), next(day(1)), false),
        Case("in the library early", day(-6), next(day(1), file = "/e2.mkv"), true),
        Case("a stream's copy on disk early", day(-6), next(day(1), onDisk = true), true),
        Case("announced without a date", day(-7), next(null), false),
        Case("a show with no dates", null, next(null), true),
        Case("watching an ordinary early release", day(2), next(day(9)), false),
        Case("watching well ahead of the listing", day(4), next(day(11)), true),
    ).forEach { case ->
        val show = TvShow(
            id = "s1", title = "S", year = 2026, posterUrl = "",
            seasons = listOf(Season(number = 1, episodes = listOf(Episode(id = "e1", number = 1, title = "One", airDate = case.playing), case.next))),
        )
        assertEquals("e2".takeIf { case.offered }, followingEpisode(show, "e1", today)?.third?.id, case.name)
    }
}
