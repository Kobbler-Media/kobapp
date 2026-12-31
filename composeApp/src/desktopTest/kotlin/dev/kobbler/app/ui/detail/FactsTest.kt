package dev.kobbler.app.ui.detail

import dev.kobbler.app.data.Movie
import dev.kobbler.app.data.TvShow
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class FactsTest {
    @Test
    fun `a page lists only the facts it knows`() {
        val movie = Movie(id = "m", title = "Raw", year = 2017, posterUrl = "")
        assertEquals(emptyList(), movieFacts(movie))
        assertEquals(
            listOf("Directors" to "A, B", "Writer" to "C", "Released" to "Mar 10, 2017", "Original title" to "Grave"),
            movieFacts(movie.copy(directors = listOf("A", "B"), writers = listOf("C"), releaseDate = LocalDate(2017, 3, 10), originalTitle = "Grave")),
        )

        assertEquals(emptyList(), movieFacts(movie.copy(releaseDate = LocalDate(2017, 3, 10)), released = false), "a release line above says it already")

        val show = TvShow(id = "s", title = "Dark", year = 2017, posterUrl = "")
        assertEquals(emptyList(), showFacts(show))
        assertEquals(
            listOf("Created by" to "A, B", "First aired" to "Dec 1, 2017", "Status" to "Ended"),
            showFacts(show.copy(creators = listOf("A", "B"), firstAired = LocalDate(2017, 12, 1), status = "Ended", episodeLength = "50m")),
        )
    }
}
