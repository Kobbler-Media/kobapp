package dev.kobbler.app.data

import kotlin.test.Test
import kotlin.test.assertEquals

class RecentDropsTest {
    private fun added(id: String, link: String?, type: String = "episode", watched: Boolean = false) =
        RecentlyAddedItem(itemType = type, id = id, title = id, subtitle = "S01E0$id", imageUrl = "", link = link, watched = watched)

    @Test
    fun `a season landing is one card counting its episodes, where its newest was`() {
        val row = listOf(
            added("1", "/tv/a", watched = true), added("m", "/movies/m", type = "movie"),
            added("2", "/tv/a"), added("3", "/tv/a"), added("4", "/tv/b", watched = true), added("5", null), added("6", null),
        ).groupedDrops()

        assertEquals(listOf("1", "m", "4", "5", "6"), row.map { it.id })
        assertEquals("3 new episodes", row[0].subtitle)
        assertEquals(listOf(false, true), listOf(row[0].watched, row[2].watched))
        assertEquals("S01E04", row[2].subtitle)
    }
}
