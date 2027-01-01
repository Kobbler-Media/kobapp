package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.AnyLanguage
import dev.kobbler.app.data.Lookup
import dev.kobbler.app.data.NamedChoice
import dev.kobbler.app.data.ReleasePeriod
import dev.kobbler.app.data.ReleaseYears
import dev.kobbler.app.data.ShowStatus
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.TitleList
import dev.kobbler.app.data.TitleNarrow
import dev.kobbler.app.data.dateTyped
import kotlinx.datetime.LocalDate

internal class Choice<out F>(val label: String, val filter: F)

/** One way to narrow a list, and what it is set to now. In the sheet it stands under [section]. */
internal sealed class FilterField<out F>(val title: String, val value: String, val narrowed: Boolean, val section: String) {
    /** What it is set to, for a heading that has shut it away. */
    open fun said(names: Map<Pair<Lookup, Int>, String>): String = value

    class Pick<out F>(title: String, value: String, narrowed: Boolean, val choices: List<Choice<F>>, section: String = title) :
        FilterField<F>(title, value, narrowed, section)

    class Several(title: String, val options: List<NamedChoice>, val picked: List<Int>, section: String, val with: (List<Int>) -> TitleFilter) :
        FilterField<TitleFilter>(title, "", picked.isNotEmpty(), section) {
        override fun said(names: Map<Pair<Lookup, Int>, String>) = options.filter { it.id in picked }.joinToString(", ") { it.name }
    }

    class Find(
        title: String,
        val hint: String,
        val what: Lookup,
        val picked: List<Int>,
        section: String,
        val single: Boolean = false,
        val leavesOut: Boolean = false,
        val with: (List<Int>) -> TitleFilter,
    ) : FilterField<TitleFilter>(title, "", picked.isNotEmpty(), section) {
        override fun said(names: Map<Pair<Lookup, Int>, String>) =
            picked.joinToString(", ") { (if (leavesOut) "not " else "") + (names[what to it] ?: "…") }
    }

    /** [with] is null for text it can't read. */
    class Typed<out F>(title: String, val text: String?, val hint: String, section: String = title, val numeric: Boolean = false, val with: (String) -> F?) :
        FilterField<F>(title, text.orEmpty(), text != null, section) {
        override fun said(names: Map<Pair<Lookup, Int>, String>) = "$title $text"
    }
}

/** What a group of filters is set to, all that shows of it while it is shut. */
internal fun List<FilterField<TitleFilter>>.said(names: Map<Pair<Lookup, Int>, String>): String =
    filter { it.narrowed }.joinToString(", ") { it.said(names) }.ifEmpty { singleOrNull()?.takeIf { it.section in AlwaysOneOf }?.value ?: "Any" }

private const val Released = "Released"
private const val Ratings = "Ratings"
private const val Origin = "Where it is from"
private const val About = "About"
private const val Details = "Details"

private const val SortBy = "Sort by"
private const val TrendingOver = "Trending"
private const val Language = "Language"
private const val Owned = "Titles you have"

/** The sheet's headings from the top; one that isn't here comes last. */
internal val FilterSections = listOf("Genre", SortBy, TrendingOver, Released, Ratings, Origin, About, Details, Language)

/** Where one choice always holds, so nothing picked is not the same as any. */
private val AlwaysOneOf = setOf(SortBy, TrendingOver, Language, Owned)

private fun <T, F> picks(title: String, now: T, plain: T, options: List<T>, label: (T) -> String, section: String = title, with: (T) -> F) =
    FilterField.Pick(title, label(now), now != plain, options.map { Choice(label(it), with(it)) }, section)

private val Scores = listOf(null, 5, 6, 7, 8)
private fun scoreLabel(score: Int?) = score?.let { "$it+" } ?: "Any score"

/** What a search for films and shows can be held to. */
internal fun narrowFields(now: TitleNarrow, genres: List<String>): List<FilterField.Pick<TitleNarrow>> = listOf(
    picks("Genre", now.genre, null, listOf(null) + genres, { it ?: "Any genre" }) { now.copy(genre = it) },
    picks("Score", now.minScore, null, Scores, ::scoreLabel) { now.copy(minScore = it) },
    picks("Year", now.years, null, listOf(null) + ReleaseYears.entries, { it?.label ?: "Any year" }) { now.copy(years = it) },
)

/** What everyone reaches for: in the open where there is room, first in the sheet where there is not. */
internal fun commonFields(now: TitleFilter, offered: TitleChoices): List<FilterField.Pick<TitleFilter>> {
    val plain = TitleFilter(now.list)
    return listOfNotNull(
        FilterField.Pick(
            "Genre", now.genre ?: "All genres", now.genre != null,
            listOf(Choice("All genres", now.copy(genre = null))) + offered.genresFor(now.kind).map { Choice(it, now.copy(genre = it)) },
        ),
        FilterField.Pick(SortBy, now.sort?.label.orEmpty(), now.sort != plain.sort, now.list.sorts.map { Choice(it.label, now.copy(sort = it)) }),
        picks(TrendingOver, now.today, false, listOf(false, true), { if (it) "Today" else "This week" }) { now.copy(today = it) }
            .takeIf { now.list == TitleList.Trending },
        picks(Released, now.period, plain.period, ReleasePeriod.entries, { if (now.list == TitleList.Upcoming) it.ahead else it.label }) { now.copy(period = it) }
            .takeIf { now.list != TitleList.Everything },
        // Nobody has rated what isn't out.
        picks("Score", now.minScore, null, Scores, { if (it == null) scoreLabel(it) else "Rated ${scoreLabel(it)}" }, Ratings) { now.copy(minScore = it) }.takeIf { now.list != TitleList.Upcoming },
    ).filter { it.choices.size > 1 }
}

/** The rest, which only the sheet has. */
internal fun moreFields(now: TitleFilter, offered: TitleChoices): List<FilterField<TitleFilter>> {
    val plain = TitleFilter(now.list)
    fun <T> orAny(title: String, any: String, now: T?, options: List<T>, section: String, label: (T) -> String, with: (T?) -> TitleFilter) =
        picks(title, now, null, listOf<T?>(null) + options, { it?.let(label) ?: any }, section, with).takeIf { options.isNotEmpty() }
    fun runtime(title: String, minutes: Int?, with: (Int?) -> TitleFilter) =
        FilterField.Typed(title, minutes?.toString(), "minutes", Details, numeric = true) { typed ->
            if (typed.isBlank()) with(null) else typed.trim().toIntOrNull()?.takeIf { it > 0 }?.let(with)
        }
    fun date(title: String, on: LocalDate?, year: String, end: Boolean, with: (LocalDate?) -> TitleFilter) =
        FilterField.Typed(title, on?.toString(), "$year or $year-${if (end) "12-31" else "05-31"}", Released) { typed ->
            if (typed.isBlank()) with(null) else dateTyped(typed, end)?.let(with)
        }

    val films = now.kind != TitleKind.Shows
    val shows = now.kind != TitleKind.Movies
    val narrows = now.list.narrows
    // What a studio, network or subject has is wanted as it is; the server sees it the same way.
    val namesASource = narrows && (now.studio != null && films || now.network != null && shows || now.keywords.isNotEmpty())
    val usualLanguage = if (namesASource) AnyLanguage else offered.defaultLanguage
    val languages = (listOf(usualLanguage, AnyLanguage) + offered.languages.map { it.id }).distinct()
    val hidesOwned = now.owned?.not() ?: offered.hidesOwned
    return listOfNotNull(
        date("From", now.from, "1990", end = false) { now.copy(from = it) },
        date("Until", now.to, "1999", end = true) { now.copy(to = it) },
        picks("Votes", now.minVotes, plain.minVotes, listOf(0, 10, 50, 500), { if (it == 0) "Any votes" else "$it+ votes" }, Ratings) { now.copy(minVotes = it) }
            .takeIf { now.list != TitleList.Upcoming && now.list != TitleList.Everything },
        FilterField.Several("Streaming on", offered.services, now.services, Origin) { now.copy(services = it) }.takeIf { narrows && offered.services.isNotEmpty() },
        FilterField.Find("Studio", "A24, Pixar…", Lookup.Studios, listOfNotNull(now.studio), Origin, single = true) { now.copy(studio = it.lastOrNull()) }
            .takeIf { narrows && films },
        orAny("Network", "Any network", now.network, offered.networks.map { it.id }, Origin, { id -> offered.networks.find { it.id == id }?.name ?: "…" }) {
            now.copy(network = it)
        }.takeIf { narrows && shows },
        FilterField.Find("About", "Heist, time travel…", Lookup.Keywords, now.keywords, About) { now.copy(keywords = it) }.takeIf { narrows },
        FilterField.Find("Not about", "Anything to leave out", Lookup.Keywords, now.withoutKeywords, About, leavesOut = true) { now.copy(withoutKeywords = it) }.takeIf { narrows },
        orAny("Age rating", "Any rating", now.certificate, offered.certificates, Details, { it }) { now.copy(certificate = it) }.takeIf { narrows && films },
        orAny("Status", "Any status", now.status, ShowStatus.entries, Details, { it.label }) { now.copy(status = it) }.takeIf { narrows && shows },
        runtime("Runs at least", now.runtimeMin) { now.copy(runtimeMin = it) }.takeIf { narrows },
        runtime("Runs at most", now.runtimeMax) { now.copy(runtimeMax = it) }.takeIf { narrows },
        picks(Language, now.language ?: usualLanguage, usualLanguage, languages, offered::languageLabel) { now.copy(language = it.takeIf { it != usualLanguage }) }
            .takeIf { offered.languages.isNotEmpty() },
        FilterField.Pick(
            Owned, ownedLabel(hidesOwned), hidesOwned != offered.hidesOwned,
            listOf(true, false).map { hide -> Choice(ownedLabel(hide), now.copy(owned = if (hide == offered.hidesOwned) null else !hide)) },
        ),
    )
}

private fun TitleChoices.languageLabel(id: String) = if (id == AnyLanguage) "Any language" else languages.find { it.id == id }?.name ?: id

private fun ownedLabel(hide: Boolean) = if (hide) "Hide them" else "Show them"

/** Without anything [moreFields] can set. */
internal fun TitleFilter.withoutMore() = TitleFilter(list, kind, sort, period, minScore = minScore, genre = genre, today = today)
