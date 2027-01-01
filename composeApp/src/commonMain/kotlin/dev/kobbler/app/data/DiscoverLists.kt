package dev.kobbler.app.data

import androidx.compose.runtime.Immutable
import io.ktor.http.encodeURLParameter
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** A whole list behind a row on Home. The server can't sort Trending, and can narrow it by less. */
enum class TitleList(val title: String, val param: String, val sorts: List<TitleSort>, val narrows: Boolean = true, val besideOthers: String? = title) {
    New("New", "new", TitleSort.entries, besideOthers = "New releases"),
    /** Only the order a narrowed list comes in, so its name goes there. */
    Popular("Popular", "popular", listOf(TitleSort.Popular, TitleSort.Newest, TitleSort.Rating), besideOthers = null),
    Trending("Trending", "trending", emptyList(), narrows = false),
    Upcoming("Upcoming", "upcoming", emptyList()),
    /** Every row of the Discover page at once. */
    Everything("Discover", "browse", emptyList()),
}

enum class TitleKind(val label: String, val param: String?) {
    All("All", null),
    Movies("Movies", "movie"),
    Shows("TV shows", "tv"),
}

enum class TitleSort(val label: String, val param: String) {
    Newest("Newest", "newest"),
    Popular("Most popular", "popular"),
    Rating("Highest rated", "rating"),
}

enum class ReleasePeriod(val label: String, val ahead: String, val days: Int) {
    // Further back than film goes.
    All("All time", "Any time", 55_000),
    Month("Past month", "Next month", 30),
    Quarter("Past 3 months", "Next 3 months", 90),
    Year("Past year", "Next year", 365),
}

enum class ShowStatus(val label: String, val param: String) {
    Returning("Still running", "returning"),
    Ended("Ended", "ended"),
    Cancelled("Cancelled", "cancelled"),
}

@Immutable
@Serializable
data class NamedChoice(val id: Int, val name: String)

@Immutable
@Serializable
data class LanguageChoice(val id: String, val name: String)

/** Stands for titles in every language, where a code would name one. */
const val AnyLanguage = "any"

/** What the server can narrow a list by. */
@Immutable
@Serializable
data class TitleChoices(
    val genres: List<String> = emptyList(),
    @SerialName("genre_art") val genreArt: Map<String, String> = emptyMap(),
    /** Which of movie and tv a genre has; one it leaves out has both. */
    @SerialName("genre_kinds") val genreKinds: Map<String, List<String>> = emptyMap(),
    val services: List<NamedChoice> = emptyList(),
    val networks: List<NamedChoice> = emptyList(),
    val studios: List<NamedChoice> = emptyList(),
    val languages: List<LanguageChoice> = emptyList(),
    /** What titles are in unless asked for: a code, or [AnyLanguage]. */
    @SerialName("default_language") val defaultLanguage: String = AnyLanguage,
    val certificates: List<String> = emptyList(),
    @SerialName("hides_owned") val hidesOwned: Boolean = false,
) {
    fun genresFor(kind: TitleKind): List<String> = genres.filter { hasGenre(it, kind) }

    fun hasGenre(genre: String, kind: TitleKind): Boolean = kind.param == null || genreKinds[genre]?.contains(kind.param) != false
}

/** Things too many to list, found by part of their name. */
enum class Lookup(val param: String) { Keywords("keywords"), Studios("studios") }

@Immutable
data class TitleFilter(
    val list: TitleList = TitleList.New,
    val kind: TitleKind = TitleKind.All,
    val sort: TitleSort? = list.sorts.firstOrNull(),
    val period: ReleasePeriod = ReleasePeriod.All,
    val minVotes: Int = if (list == TitleList.New) 10 else 0,
    val minScore: Int? = null,
    val genre: String? = null,
    val services: List<Int> = emptyList(),
    val keywords: List<Int> = emptyList(),
    val withoutKeywords: List<Int> = emptyList(),
    val studio: Int? = null,
    val network: Int? = null,
    /** A code or [AnyLanguage]; null leaves it to the server's setting. */
    val language: String? = null,
    val runtimeMin: Int? = null,
    val runtimeMax: Int? = null,
    val certificate: String? = null,
    val status: ShowStatus? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val today: Boolean = false,
    /** Whether titles there is a file of show; null leaves it to the server's setting. */
    val owned: Boolean? = null,
) {
    // Any date and any votes are what Popular and Trending are without being asked. Asking for all time
    // would leave out what is still to come.
    private val saysAll get() = list == TitleList.New

    /** What narrows the list, as a Home row keeps it. */
    fun params(): Map<String, String> = buildMap {
        fun say(name: String, value: Any?) { if (value != null) put(name, value.toString()) }
        fun ids(name: String, ids: List<Int>) = say(name, ids.joinToString(",").ifEmpty { null })
        val films = kind != TitleKind.Shows
        val shows = kind != TitleKind.Movies
        say("type", kind.param)
        say("sort", sort?.param)
        say("genre", genre)
        say("from", from)
        say("to", to)
        if (from == null && to == null) say("days", period.days.takeIf { saysAll || period != ReleasePeriod.All })
        say("min_votes", minVotes.takeIf { saysAll || it > 0 })
        say("min_score", minScore)
        ids("service", services)
        ids("keywords", keywords)
        ids("without_keywords", withoutKeywords)
        say("studio", studio.takeIf { films })
        say("certificate", certificate.takeIf { films })
        say("network", network.takeIf { shows })
        say("status", status?.param.takeIf { shows })
        say("language", language)
        say("runtime_min", runtimeMin)
        say("runtime_max", runtimeMax)
        say("window", "day".takeIf { today })
    }

    fun query(cursor: String?): String {
        val asked = params() + listOfNotNull(owned?.let { "owned" to if (it) "show" else "hide" }, cursor?.let { "cursor" to it })
        return asked.entries.joinToString("&") { (name, value) -> "$name=${value.encodeURLParameter()}" }
    }

    companion object {
        fun of(list: TitleList, params: Map<String, String>): TitleFilter {
            fun ids(name: String) = params[name]?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty()
            fun int(name: String) = params[name]?.toIntOrNull()
            val plain = TitleFilter(list)
            return TitleFilter(
                list = list,
                kind = TitleKind.entries.find { it.param == params["type"] } ?: TitleKind.All,
                sort = list.sorts.find { it.param == params["sort"] } ?: plain.sort,
                period = ReleasePeriod.entries.find { it.days == int("days") } ?: plain.period,
                minVotes = int("min_votes") ?: plain.minVotes,
                minScore = int("min_score"),
                genre = params["genre"],
                services = ids("service"),
                keywords = ids("keywords"),
                withoutKeywords = ids("without_keywords"),
                studio = int("studio"),
                network = int("network"),
                language = params["language"],
                runtimeMin = int("runtime_min"),
                runtimeMax = int("runtime_max"),
                certificate = params["certificate"],
                status = ShowStatus.entries.find { it.param == params["status"] },
                from = parseIsoDate(params["from"]),
                to = parseIsoDate(params["to"]),
                today = params["window"] == "day",
            )
        }
    }
}

/** A date as someone types it: a whole one, or a year for its first or last day. */
fun dateTyped(text: String, end: Boolean): LocalDate? {
    val typed = text.trim()
    return parseIsoDate(if (typed.length == 4) (if (end) "$typed-12-31" else "$typed-01-01") else typed)
}

@Serializable
data class SeeAllDto(val list: String, val params: Map<String, String> = emptyMap()) {
    fun toFilter(): TitleFilter? = TitleList.entries.find { it.param == list }?.let { TitleFilter.of(it, params) }
}

/** A row of films and shows on everyone's Home. */
@Immutable
@Serializable
data class HomeRowSetting(
    val id: String? = null,
    val title: String,
    val list: String,
    val params: Map<String, String> = emptyMap(),
    val hidden: Boolean = false,
    /** Made here rather than one of the usual rows. */
    val custom: Boolean = false,
)

@Serializable
data class HomeRowsDto(val rows: List<HomeRowSetting>)

@Serializable
data class DiscoverListDto(
    val items: List<DiscoverItemDto> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
)

/** The rows of the Discover page. */
@Immutable
data class DiscoverRows(val forYou: List<ForYouItem> = emptyList(), val sections: List<DiscoverSection> = emptyList())

@Serializable
internal data class DiscoverBrowseDto(
    val rows: List<DiscoverSectionDto> = emptyList(),
    @SerialName("for_you") val forYou: List<JsonObject> = emptyList(),
)

class DiscoverListPage(val items: List<DiscoverItem>, val next: String?)
