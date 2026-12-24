package dev.kobbler.app.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals

class ChannelColumnTest {
    private fun channel(id: String, number: String?) = PlayerChannel(id, id, number, null, emptyList())
    private val column = ChannelColumn(listOf(channel("a", "10"), channel("b", "2"), channel("c", "2-1"), channel("d", null)))

    @Test
    fun rowsGoRoundInTheirOwnOrder() {
        assertEquals("b", column.beside("a", 1)?.id)
        assertEquals("d", column.beside("a", -1)?.id)
        assertEquals("a", column.beside("d", 1)?.id)
        assertEquals(null, ChannelColumn(emptyList()).beside("a", 1))
    }

    @Test
    fun channelButtonsGoByNumberAndFallBackToRows() {
        assertEquals("c", column.nextNumber("b", 1)?.id)
        assertEquals("a", column.nextNumber("c", 1)?.id)
        assertEquals("b", column.nextNumber("a", 1)?.id)
        assertEquals("a", column.nextNumber("d", 1)?.id)
        assertEquals("a", column.numbered("10")?.id)
        assertEquals(null, column.numbered("1"))
    }
}
