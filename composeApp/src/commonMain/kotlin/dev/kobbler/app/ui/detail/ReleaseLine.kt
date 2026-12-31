package dev.kobbler.app.ui.detail

import dev.kobbler.app.data.ReleaseDates
import dev.kobbler.app.ui.detail.tvshow.monthDay
import kotlinx.datetime.LocalDate

/** How long after its opening a film still counts as showing. */
private const val RunDays = 120

/** Where a film can be seen, in a few words, as the web says it: the best that is true already, or what comes next. */
internal fun releaseLine(dates: ReleaseDates?, released: LocalDate?, today: LocalDate): String? {
    val out = { date: LocalDate? -> date != null && date <= today }
    val cinema = listOfNotNull(dates?.theatrical, dates?.theatricalLimited).minOrNull()
    if (out(dates?.digital)) return "Digital"
    if (out(dates?.physical)) return "On disc"
    if (cinema != null && cinema <= today) {
        val place = if (today.toEpochDays() - cinema.toEpochDays() <= RunDays) "In cinemas" else "Released"
        return listOfNotNull(place, dates?.digital?.let { "Digital ${it.short(today)}" }).joinToString(" · ")
    }
    val next = listOf("In cinemas" to cinema, "Digital" to dates?.digital, "On disc" to dates?.physical)
        .mapNotNull { (name, date) -> date?.let { name to it } }
        .minByOrNull { it.second }
    if (next != null) return "${next.first} ${next.second.short(today)}"
    return released?.let { if (it <= today) "Released" else "Out ${it.short(today)}" }
}

private fun LocalDate.short(today: LocalDate) = if (year == today.year) monthDay(this) else "${monthDay(this)}, $year"
