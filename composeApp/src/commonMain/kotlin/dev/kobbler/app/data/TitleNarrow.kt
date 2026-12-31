package dev.kobbler.app.data

import androidx.compose.runtime.Immutable
import io.ktor.http.encodeURLParameter
import kotlinx.datetime.LocalDate

enum class ReleaseYears(val label: String, val from: Int?, val to: Int?) {
    Twenties("2020s", 2020, null),
    Tens("2010s", 2010, 2019),
    Noughties("2000s", 2000, 2009),
    Nineties("1990s", 1990, 1999),
    Eighties("1980s", 1980, 1989),
    Older("Before 1980", null, 1979),
}

/** What a search for films and shows is held to besides its words. */
@Immutable
data class TitleNarrow(val genre: String? = null, val minScore: Int? = null, val years: ReleaseYears? = null) {
    val narrows: Boolean get() = this != TitleNarrow()

    internal val query: String
        get() = listOf("genre" to genre, "min_score" to minScore, "year_from" to years?.from, "year_to" to years?.to)
            .filter { it.second != null }
            .joinToString("") { (name, value) -> "&$name=${value.toString().encodeURLParameter()}" }

    /** Everything that matches, for when there are no words to search for. */
    fun toFilter(kind: TitleKind): TitleFilter = TitleFilter(
        TitleList.Popular,
        kind = kind,
        genre = genre,
        minScore = minScore,
        from = years?.from?.let { LocalDate(it, 1, 1) },
        to = years?.to?.let { LocalDate(it, 12, 31) },
    )
}
