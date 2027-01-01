package dev.kobbler.app.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class AddUnseenTest {
    private fun added(held: String, page: String, at: Int? = null) = held.toMutableList()
        .apply { if (at == null) addUnseen(page.toList()) { it } else addUnseen(page.toList(), at) { it } }
        .joinToString("")

    @Test
    fun `each row is held once however the pages overlap`() {
        assertEquals("abcd", added("ab", "cd"))
        assertEquals("abcd", added("abc", "bcd"))
        assertEquals("abc", added("a", "bbc"))
        assertEquals("ab", added("", "aba"))
        assertEquals("abcd", added("cd", "abc", at = 0))
    }
}
