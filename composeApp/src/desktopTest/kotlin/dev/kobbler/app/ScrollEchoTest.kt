package dev.kobbler.app

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScrollEchoTest {

    private fun recorded(): List<Pair<Long, Offset>> =
        javaClass.getResource("/nucleus-touchpad-scroll.txt")!!.readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line -> line.split(' ').let { (t, x, y) -> t.toLong() to Offset(x.toFloat(), y.toFloat()) } }

    @Test
    fun `a touchpad swipe keeps its movement and loses the reversed notch beside each step`() {
        val echo = ScrollEcho()
        val events = recorded()
        val kept = events.filterNot { (at, delta) -> echo.isEcho(delta, at) }
        // Every step of the swipe still lands; what is left of the echoes is the one that leads a
        // swipe, before any step says which way it goes.
        val steps = events.count { (_, d) -> d.x !in setOf(-1f, 0f, 1f) || d.y !in setOf(-1f, 0f, 1f) }
        assertEquals(steps, kept.count { (_, d) -> d.x !in setOf(-1f, 0f, 1f) || d.y !in setOf(-1f, 0f, 1f) })
        val shakes = kept.zipWithNext().count { (a, b) ->
            val (_, step) = a
            val (at, notch) = b
            at - a.first <= 150 && notch.x in setOf(-1f, 1f) && step.x * notch.x < 0 && step.x !in setOf(-1f, 1f)
        }
        assertEquals(0, shakes, "notches still pulling against the swipe")
    }

    @Test
    fun `a mouse wheel keeps every notch, either way`() {
        val echo = ScrollEcho()
        val notches = listOf(0L to 1f, 30L to 1f, 60L to -1f, 90L to -1f, 300L to 1f)
        notches.forEach { (at, y) -> assertEquals(false, echo.isEcho(Offset(0f, y), at), "notch $y at $at") }
    }

    @Test
    fun `a real reversal after a pause is kept`() {
        val echo = ScrollEcho()
        echo.isEcho(Offset(-8f, 0f), 0)
        assertEquals(false, echo.isEcho(Offset(1f, 0f), 200))
    }
}
