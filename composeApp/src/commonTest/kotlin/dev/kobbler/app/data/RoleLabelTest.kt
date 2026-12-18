package dev.kobbler.app.data

import kotlin.test.Test
import kotlin.test.assertEquals

class RoleLabelTest {

    @Test
    fun rolesReadAsTheWebNamesThem() {
        listOf(
            Triple("admin", false, "Admin"),
            Triple("contributor", false, "Contributor"),
            Triple("viewer", false, "Member"),
            Triple("something-new", false, "Member"),
            Triple("viewer", true, "Kids profile"),
            Triple("contributor", true, "Kids profile"),
        ).forEach { (role, kids, want) -> assertEquals(want, roleLabel(role, kids), "$role kids=$kids") }
    }
}
