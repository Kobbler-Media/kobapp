package dev.kobbler.app.ui.dashboard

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

internal class Choice<out F>(val label: String, val filter: F)

/** One way to narrow a list, and what it is set to now. */
internal sealed class FilterField<out F>(val title: String, val value: String, val narrowed: Boolean) {
    class Pick<out F>(title: String, value: String, narrowed: Boolean, val choices: List<Choice<F>>) : FilterField<F>(title, value, narrowed)

    class Several(title: String, value: String, val options: List<NamedChoice>, val picked: List<Int>, val with: (List<Int>) -> TitleFilter) :
        FilterField<TitleFilter>(title, value, picked.isNotEmpty())

    class Find(
        title: String,
        value: String,
        val hint: String,
        val what: Lookup,
        val picked: List<Int>,
        val single: Boolean = false,
        val with: (List<Int>) -> TitleFilter,
    ) : FilterField<TitleFilter>(title, value, picked.isNotEmpty())

    /** [with] is null for text it can't read. */
    class Typed<out F>(title: String, val text: String?, val hint: String, val with: (String) -> F?) :
        FilterField<F>(title, text ?: "Any", text != null)
}

private fun <T, F> picks(title: String, now: T, plain: T, options: List<T>, label: (T) -> String, with: (T) -> F) =
    FilterField.Pick(title, label(now), now != plain, options.map { Choice(label(it), with(it)) })

private val Scores = listOf(null, 5, 6, 7, 8)
private fun scoreLabel(score: Int?) = score?.let { "$it+" } ?: "Any score"

/** What a search for films and shows can be held to. */
internal fun narrowFields(now: TitleNarrow, genres: List<String>): List<FilterField.Pick<TitleNarrow>> = listOf(
    picks("Genre", now.genre, null, listOf(null) + genres, { it ?: "Any genre" }) { now.copy(genre = it) },
    picks("Score", now.minScore, null, Scores, ::scoreLabel) { now.copy(minScore = it) },
    picks("Year", now.years, null, listOf(null) + ReleaseYears.entries, { it?.label ?: "Any year" }) { now.copy(years = it) },
)

/** What everyone reaches for, a chip each. */
internal fun commonFields(now: TitleFilter, offered: TitleChoices): List<FilterField<TitleFilter>> {
    val plain = TitleFilter(now.list)
    return listOfNotNull(
        FilterField.Pick(
            "Genre", now.genre ?: "Genre", now.genre != null,
            listOf(Choice("All genres", now.copy(genre = null))) + offered.genresFor(now.kind).map { Choice(it, now.copy(genre = it)) },
        ),
        picks("Trending", now.today, false, listOf(false, true), { if (it) "Today" else "This week" }) { now.copy(today = it) }
            .takeIf { now.list == TitleList.Trending },
        picks("Released", now.period, plain.period, ReleasePeriod.entries, { if (now.list == TitleList.Upcoming) it.ahead else it.label }) { now.copy(period = it) }
            .takeIf { now.list != TitleList.Everything },
        // Nobody has rated what isn't out.
        picks("Score", now.minScore, null, Scores, ::scoreLabel) { now.copy(minScore = it) }.takeIf { now.list != TitleList.Upcoming },
        FilterField.Pick("Sort", now.sort?.label.orEmpty(), now.sort != plain.sort, now.list.sorts.map { Choice(it.label, now.copy(sort = it)) }),
    ).filter { it.choices.size > 1 }
}

/** The rest, behind "More filters". */
internal fun moreFields(now: TitleFilter, offered: TitleChoices, name: (Lookup, Int) -> String?): List<FilterField<TitleFilter>> {
    val plain = TitleFilter(now.list)
    fun named(what: Lookup, ids: List<Int>) = ids.joinToString(", ") { name(what, it) ?: "…" }.ifEmpty { "Any" }
    fun runtime(title: String, minutes: Int?, with: (Int?) -> TitleFilter) =
        picks(title, minutes, null, (listOf(null, 30, 60, 90, 120, 150, 180) + minutes).distinct(), { it?.let { m -> "$m minutes" } ?: "Any length" }, with)
    fun <T> orAny(title: String, any: String, now: T?, options: List<T>, label: (T) -> String, with: (T?) -> TitleFilter) =
        picks(title, now, null, listOf<T?>(null) + options, { it?.let(label) ?: any }, with).takeIf { options.isNotEmpty() }

    val films = now.kind != TitleKind.Shows
    val shows = now.kind != TitleKind.Movies
    val narrowing = if (!now.list.narrows) emptyList() else listOfNotNull(
        FilterField.Several(
            "Streaming on",
            now.services.joinToString(", ") { id -> offered.services.find { it.id == id }?.name ?: "…" }.ifEmpty { "Any service" },
            offered.services, now.services,
        ) { now.copy(services = it) }.takeIf { offered.services.isNotEmpty() },
        FilterField.Find("About", named(Lookup.Keywords, now.keywords), "Heist, time travel…", Lookup.Keywords, now.keywords) { now.copy(keywords = it) },
        FilterField.Find("Not about", named(Lookup.Keywords, now.withoutKeywords).replace("Any", "Nothing left out"), "Anything to leave out", Lookup.Keywords, now.withoutKeywords) {
            now.copy(withoutKeywords = it)
        },
        FilterField.Find("Studio", named(Lookup.Studios, listOfNotNull(now.studio)), "A24, Pixar…", Lookup.Studios, listOfNotNull(now.studio), single = true) {
            now.copy(studio = it.lastOrNull())
        }.takeIf { films },
        orAny("Age rating", "Any rating", now.certificate, offered.certificates, { it }) { now.copy(certificate = it) }.takeIf { films },
        orAny("Network", "Any network", now.network, offered.networks.map { it.id }, { id -> offered.networks.find { it.id == id }?.name ?: "…" }) {
            now.copy(network = it)
        }.takeIf { shows },
        orAny("Status", "Any status", now.status, ShowStatus.entries, { it.label }) { now.copy(status = it) }.takeIf { shows },
        runtime("Runs at least", now.runtimeMin) { now.copy(runtimeMin = it) },
        runtime("Runs at most", now.runtimeMax) { now.copy(runtimeMax = it) },
    )
    val hidesOwned = now.owned?.not() ?: offered.hidesOwned
    return narrowing + listOfNotNull(
        orAny("Language", "Any language", now.language, offered.languages.map { it.id }, { id -> offered.languages.find { it.id == id }?.name ?: id }) {
            now.copy(language = it)
        },
        FilterField.Typed("Released from", now.from?.toString(), "1990 or 1990-05-31") { text -> dateTyped(text, end = false)?.let { now.copy(from = it) } ?: now.copy(from = null).takeIf { text.isBlank() } },
        FilterField.Typed("Released until", now.to?.toString(), "1999 or 1999-12-31") { text -> dateTyped(text, end = true)?.let { now.copy(to = it) } ?: now.copy(to = null).takeIf { text.isBlank() } },
        picks("Votes", now.minVotes, plain.minVotes, listOf(0, 10, 50, 500), { if (it == 0) "Any votes" else "$it+ votes" }) { now.copy(minVotes = it) }
            .takeIf { now.list != TitleList.Upcoming && now.list != TitleList.Everything },
        FilterField.Pick(
            "Titles you have", if (hidesOwned) "Hidden" else "Shown", hidesOwned != offered.hidesOwned,
            listOf(true, false).map { hide -> Choice(if (hide) "Hidden" else "Shown", now.copy(owned = if (hide == offered.hidesOwned) null else !hide)) },
        ),
    )
}
