package dev.kobbler.app.ui.detail.tvshow

import dev.kobbler.app.ui.dashboard.calendar.monthNameShort
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number

internal fun airDateLabel(date: LocalDate, today: LocalDate): String = when {
    date == today -> "Today"
    date < today -> fullDate(date)
    else -> "Airs ${shortDate(date, today)}"
}

internal fun upcomingLabel(date: LocalDate, today: LocalDate): String = when {
    date < today -> "Coming soon"
    date == today -> "Airs today"
    date.toEpochDays() - today.toEpochDays() == 1L -> "Airs tomorrow"
    else -> "Airs ${shortDate(date, today)}"
}

internal fun dayMonth(date: LocalDate): String = "${date.day} ${monthNameShort(date.month.number)}"

internal fun fullDate(date: LocalDate): String = "${dayMonth(date)} ${date.year}"

/** The year only where it is not this one. */
internal fun shortDate(date: LocalDate, today: LocalDate): String = if (date.year == today.year) dayMonth(date) else fullDate(date)
