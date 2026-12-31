package dev.kobbler.app.ui.detail.tvshow

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class AirDateLabelTest {
    private val today = LocalDate(2026, 9, 26)

    @Test
    fun labels() {
        listOf(
            LocalDate(2024, 3, 3) to "3 Mar 2024",
            LocalDate(2026, 9, 1) to "1 Sep 2026",
            today to "Today",
            LocalDate(2026, 10, 3) to "Airs 3 Oct",
            LocalDate(2027, 1, 8) to "Airs 8 Jan 2027",
        ).forEach { (date, expected) -> assertEquals(expected, airDateLabel(date, today), "for $date") }
    }
}
