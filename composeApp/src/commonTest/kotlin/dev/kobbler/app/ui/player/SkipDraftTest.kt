package dev.kobbler.app.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SkipDraftTest {
    private val duration = 3_240.0
    private val recap = SkipPart(1, "recap", 8.0, 62.0)
    private val intro = SkipPart(2, "intro", 268.0, 372.0)

    @Test
    fun an_end_stops_at_the_other_end_the_next_part_of_its_kind_and_the_file() {
        val other = SkipPart(3, "intro", 400.0, 450.0)
        val all = listOf(recap, intro, other)

        assertEquals(371.0, moveEdge(intro, all, PartEdge.Start, 900.0, duration).start)
        assertEquals(269.0, moveEdge(intro, all, PartEdge.End, 0.0, duration).end)
        assertEquals(400.0, moveEdge(intro, all, PartEdge.End, 900.0, duration).end)
        assertEquals(372.0, moveEdge(other, all, PartEdge.Start, 0.0, duration).start)
        assertEquals(duration, moveEdge(other, all, PartEdge.End, 9_000.0, duration).end)
        assertEquals(0.0, moveEdge(intro, all, PartEdge.Start, -5.0, duration).start)
    }

    @Test
    fun parts_of_different_kinds_may_overlap() {
        assertEquals(30.0, moveEdge(intro, listOf(recap, intro), PartEdge.Start, 30.0, duration).start)
    }

    @Test
    fun a_new_part_is_a_minute_and_fits_in_the_file() {
        assertEquals(100.0 to 160.0, newPart(9, "intro", 100.0, duration).let { it.start to it.end })
        assertEquals(3_200.0 to duration, newPart(9, "credits", 3_200.0, duration).let { it.start to it.end })
        assertEquals(3_180.0 to duration, newPart(9, "credits", duration, duration).let { it.start to it.end })
        assertTrue(clashes(newPart(9, "intro", 300.0, duration), listOf(intro)))
    }

    @Test
    fun times_are_typed_and_shown_to_the_tenth() {
        assertEquals(3_723.0, parseClock("1:02:03"))
        assertEquals(150.5, parseClock(" 2:30.5"))
        assertEquals(90.0, parseClock("90"))
        for (bad in listOf("", "4:61", "a:10", "1:2:3:4", "-5")) assertNull(parseClock(bad), bad)
        assertEquals("4:28", exactClock(268.0))
        assertEquals("4:28.5", exactClock(268.5))
    }

    @Test
    fun the_strip_follows_an_end_that_would_leave_it() {
        val view = viewOf(intro, duration)
        assertTrue(view.from < intro.start && view.to > intro.end)
        assertEquals(view, view.keeping(300.0, duration))
        val moved = view.keeping(view.to + 10, duration)
        assertTrue(view.to + 10 in moved.from..moved.to)
    }

    @Test
    fun only_the_kinds_that_changed_are_sent() {
        assertNull(changedKinds(listOf(recap, intro), listOf(recap, intro)))
        val (types, segments) = changedKinds(listOf(recap, intro), listOf(recap, intro.copy(end = 380.0)))!!
        assertEquals(listOf("intro"), types)
        assertEquals(listOf(268.0 to 380.0), segments.map { it.startSeconds to it.endSeconds })
        assertEquals(listOf("recap") to emptyList(), changedKinds(listOf(recap), emptyList()))
    }

    @Test
    fun ad_breaks_are_added_moved_and_removed_one_by_one() {
        val a = SkipPart(1, "ad_break", 10.0, 20.0, "a")
        val b = SkipPart(2, "ad_break", 30.0, 40.0, "b")
        val added = SkipPart(3, "ad_break", 50.0, 60.0)

        val changes = adBreakChanges(listOf(a, b), listOf(a.copy(end = 25.0), added))

        assertEquals(listOf("a" to 25.0), changes.update.map { it.id to it.end })
        assertEquals(listOf("b"), changes.remove)
        assertEquals(listOf(50.0), changes.add.map { it.start })
    }

    @Test
    fun it_opens_on_the_part_that_is_playing_or_nearest() {
        assertEquals(1, nearestPart(listOf(recap, intro), 300.0))
        assertEquals(0, nearestPart(listOf(recap, intro), 70.0))
        assertEquals(0, nearestPart(emptyList(), 70.0))
    }
}
