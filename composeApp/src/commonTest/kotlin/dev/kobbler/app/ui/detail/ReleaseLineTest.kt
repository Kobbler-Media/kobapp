package dev.kobbler.app.ui.detail

import dev.kobbler.app.data.ReleaseDates
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class ReleaseLineTest {
    private val today = LocalDate(2026, 11, 20)
    private fun day(month: Int, day: Int, year: Int = 2026) = LocalDate(year, month, day)

    private class Case(val name: String, val dates: ReleaseDates?, val released: LocalDate?, val line: String?)

    private val cases = listOf(
        Case("digital is best", ReleaseDates(theatrical = day(10, 1), digital = today), null, "Digital"),
        Case("disc without digital", ReleaseDates(physical = day(11, 1)), null, "On disc"),
        Case("showing", ReleaseDates(theatrical = day(11, 12)), null, "In cinemas"),
        Case("showing, with a day for home", ReleaseDates(theatrical = day(11, 12), digital = day(12, 14)), null, "In cinemas · Digital Dec 14"),
        Case("long past its run", ReleaseDates(theatrical = day(1, 1, 2020)), null, "Released"),
        Case("the first of what is to come", ReleaseDates(theatrical = day(3, 5, 2027), digital = day(5, 1, 2027)), null, "In cinemas Mar 5, 2027"),
        Case("a plain date behind us", null, day(5, 1, 2024), "Released"),
        Case("a plain date ahead", ReleaseDates(), day(12, 9), "Out Dec 9"),
        Case("nothing known", null, null, null),
    )

    @Test
    fun `a film says the best way to see it or what comes next`() {
        for (case in cases) assertEquals(case.line, releaseLine(case.dates, case.released, today), case.name)
    }
}
