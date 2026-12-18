package dev.kobbler.app.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileCanWantTest {
    private fun profile(role: String, isKids: Boolean = false) =
        Profile(id = "p", token = "t", apiUrl = "http://kobbler", role = role, isKids = isKids)

    @Test
    fun `only contributors and admins outside a kids profile may add to the library`() {
        val cases = listOf(
            Triple("admin", false, true),
            Triple("contributor", false, true),
            Triple("viewer", false, false),
            Triple("", false, false),
            Triple("guest", false, false),
            Triple("admin", true, false),
            Triple("contributor", true, false),
        )
        for ((role, isKids, expected) in cases) {
            assertEquals(expected, profile(role, isKids).canWant, "role=$role kids=$isKids")
        }
    }
}
