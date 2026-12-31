package dev.kobbler.app.data

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibraryFilterTest {

    @Test
    fun each_scope_asks_the_server_for_what_it_says() {
        for ((kind, scope, asked) in listOf(
            Triple(LibraryKind.Movies, LibraryScope.All, emptyMap()),
            Triple(LibraryKind.Movies, LibraryScope.Owned, mapOf("is_in_library" to "true")),
            Triple(LibraryKind.Shows, LibraryScope.Wanted, mapOf("wanted" to "true")),
            Triple(LibraryKind.Shows, LibraryScope.Returning, mapOf("status" to "continuing")),
            Triple(LibraryKind.Shows, LibraryScope.Ended, mapOf("status" to "ended")),
            Triple(LibraryKind.Books, LibraryScope.All, mapOf("want_status" to "library_visible")),
            Triple(LibraryKind.Books, LibraryScope.Owned, mapOf("in_library" to "true")),
            Triple(LibraryKind.Audiobooks, LibraryScope.Wanted, mapOf("format" to "audiobook", "want_status" to "active")),
        )) assertEquals(asked, LibraryFilter(scope).params(kind), "$kind $scope")
    }

    @Test
    fun a_sort_and_a_name_are_no_part_of_what_letters_are_counted_in() {
        val filter = LibraryFilter(LibraryScope.Owned, LibrarySort.Largest, "Drama", "dune")
        assertEquals(mapOf("is_in_library" to "true", "genre" to "Drama"), filter.narrowing(LibraryKind.Movies))
        assertEquals(filter.narrowing(LibraryKind.Movies) + mapOf("search" to "dune", "sort" to "size_desc"), filter.params(LibraryKind.Movies))
    }

    @Test
    fun only_a_to_z_with_no_name_has_letters() {
        assertEquals(true, LibraryFilter(LibraryScope.Wanted, genre = "Drama").lettered)
        assertEquals(false, LibraryFilter(sort = LibrarySort.Added).lettered)
        assertEquals(false, LibraryFilter(name = "dune").lettered)
    }

    @Test
    fun a_card_says_what_the_list_is_ordered_by() {
        val today = LocalDate(2026, 12, 31)
        val film = LibraryUse("2026-03-04T10:00:00Z", 2_340_000_000, "2025-05-06T10:00:00Z", "2026-02-01T00:00:00Z")
        val wanted = LibraryUse("2026-03-04T10:00:00Z", null, null, null)
        assertEquals("Added Mar 4", film.note(LibrarySort.Added, LibraryKind.Movies, today))
        assertEquals("2.3 GB", film.note(LibrarySort.Largest, LibraryKind.Movies, today))
        assertEquals("Watched May 6, 2025", film.note(LibrarySort.UsedFirst, LibraryKind.Movies, today))
        assertEquals("Never read", LibraryUse(null, 5, null, null).note(LibrarySort.UsedFirst, LibraryKind.Books, today))
        assertEquals("Feb 1", film.note(LibrarySort.OldestFile, LibraryKind.Movies, today))
        assertEquals("No files", wanted.note(LibrarySort.Smallest, LibraryKind.Movies, today))
        assertNull(film.note(LibrarySort.Title, LibraryKind.Movies, today))
    }
}
