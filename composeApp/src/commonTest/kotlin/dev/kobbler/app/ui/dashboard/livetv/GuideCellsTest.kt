package dev.kobbler.app.ui.dashboard.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class GuideCellsTest {

    private fun spans(vararg shows: GuideShow) =
        guideCells(shows.toList()).map { Triple(it.shows.size, (it.start - T0).inWholeMinutes, (it.end - T0).inWholeMinutes) }

    @Test
    fun `runs of short shows become one card of up to an hour`() {
        val shorts = (0 until 10).map { show("Short $it", it * 10, it * 10 + 10) }
        assertEquals(
            listOf(Triple(6, 0L, 60L), Triple(4, 60L, 100L), Triple(1, 100L, 160L)),
            spans(*shorts.toTypedArray(), show("Film", 100, 160)),
        )
    }

    @Test
    fun `a short show on its own and a longer one are left alone`() {
        assertEquals(
            listOf(Triple(1, 0L, 30L), Triple(1, 30L, 35L), Triple(1, 35L, 51L), Triple(1, 51L, 66L)),
            spans(show("A", 0, 30), show("B", 30, 35), show("C", 35, 51), show("D", 51, 66)),
        )
    }

    @Test
    fun `a gap ends a run`() {
        assertEquals(
            listOf(Triple(2, 0L, 20L), Triple(2, 30L, 50L)),
            spans(show("A", 0, 10), show("B", 10, 20), show("C", 30, 40), show("D", 40, 50)),
        )
    }

    @Test
    fun `overlapping entries never overlap on screen`() {
        val cells = guideCells(
            listOf(show("Long", 0, 120), show("Inside", 60, 90), show("Same start", 0, 5), show("Late", 80, 140), show("Backwards", 200, 190)),
        )
        assertEquals(listOf("Long", "Inside", "Late"), cells.map { it.title })
        cells.zipWithNext { a, b -> assertTrue(a.end <= b.start, "${a.title} runs into ${b.title}") }
        assertEquals(T0 + 120.minutes, cells.first().shows.first().end, "the show itself keeps its real end")
    }

    @Test
    fun `feeds without a title contribute nothing`() {
        assertEquals(emptyList(), guideCells(listOf(show("No title available", 0, 60), show("  ", 60, 90), show("no Title Available.", 90, 100))))
    }

    @Test
    fun `a card of shorts is named after what is in it`() {
        fun title(vararg titles: String) = guideCells(titles.mapIndexed { i, t -> show(t, i * 5, i * 5 + 5) }).single().title
        assertEquals("Bluey", title("Bluey", "Bluey", "Bluey"))
        assertEquals("Bluey and Peppa Pig", title("Bluey", "Peppa Pig", "Bluey"))
        assertEquals("Bluey, Peppa Pig and 2 more", title("Bluey", "Peppa Pig", "MaeBee", "Spidey"))
    }

    @Test
    fun `a card of shorts borrows the first picture it has`() {
        val cell = guideCells(listOf(show("A", 0, 5), show("B", 5, 10, image = "b.jpg"), show("C", 10, 15, image = "c.jpg"))).single()
        assertEquals("b.jpg", cell.imageUrl)
        assertEquals("B", cell.showAt(T0 + 7.minutes)?.title)
    }

    @Test
    fun `a feed that repeats an id still gives every card its own`() {
        val cells = guideCells(listOf(show("A", 0, 30, id = "same"), show("B", 30, 60, id = "same"), show("C", 60, 90)))
        assertEquals(cells.size, cells.distinctBy { it.id }.size)
    }
}
