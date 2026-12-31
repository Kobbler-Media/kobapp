package dev.kobbler.app.data

enum class LibraryScope(val label: String) {
    All("All"),
    Owned("In library"),
    Wanted("Wanted"),
    Returning("Returning"),
    Ended("Ended"),
}

enum class LibrarySort(val key: String, val label: String, val manage: Boolean = false) {
    Title("title", "A to Z"),
    Added("created_at", "Recently added"),
    NextAiring("next_airing", "Next airing"),
    Newest("year_desc", "Newest release"),
    Oldest("year_asc", "Oldest release"),
    Best("rating_desc", "Highest rated"),
    Worst("rating_asc", "Lowest rated"),
    Largest("size_desc", "Largest", manage = true),
    Smallest("size_asc", "Smallest", manage = true),
    UsedLast("watched_desc", "Recently watched"),
    UsedFirst("watched_asc", "Least recently watched"),
    NewestFile("file_date_desc", "Newest files", manage = true),
    OldestFile("file_date_asc", "Oldest files", manage = true),
}

private val Owning = listOf(LibraryScope.All, LibraryScope.Owned, LibraryScope.Wanted)
private val BookSorts = LibrarySort.entries - setOf(
    LibrarySort.NextAiring, LibrarySort.Newest, LibrarySort.Oldest, LibrarySort.Best, LibrarySort.Worst,
)

enum class LibraryKind(
    val everything: String,
    val used: String,
    val scopes: List<LibraryScope>,
    val sorts: List<LibrarySort>,
    val hasGenres: Boolean = true,
) {
    Movies("All movies", "Watched", Owning, LibrarySort.entries - LibrarySort.NextAiring),
    Shows("All shows", "Watched", LibraryScope.entries, LibrarySort.entries),
    Sports(
        "All sports", "Watched", listOf(LibraryScope.All),
        LibrarySort.entries - setOf(LibrarySort.Newest, LibrarySort.Oldest, LibrarySort.Best, LibrarySort.Worst),
        hasGenres = false,
    ),
    Books("All books", "Read", Owning, BookSorts),
    Audiobooks("All audiobooks", "Played", Owning, BookSorts),
    ;

    val isBooks: Boolean get() = this == Books || this == Audiobooks

    fun label(sort: LibrarySort): String = when {
        this == Sports && sort == LibrarySort.NextAiring -> "Next event"
        else -> sort.label.replace("watched", used.lowercase())
    }
}

/** What a library page is narrowed to and ordered by. */
data class LibraryFilter(
    val scope: LibraryScope = LibraryScope.All,
    val sort: LibrarySort = LibrarySort.Title,
    val genre: String? = null,
    val name: String = "",
) {
    val plain: Boolean get() = this == LibraryFilter()

    /** Whether the A to Z bar can jump within the list. */
    val lettered: Boolean get() = sort == LibrarySort.Title && name.isEmpty()

    fun heading(kind: LibraryKind): String = genre ?: if (scope == LibraryScope.All) kind.everything else scope.label

    fun cacheKey(base: String): String =
        if (plain) base else "$base:${scope.name}:${sort.name}:${genre.orEmpty()}:$name"

    internal fun narrowing(kind: LibraryKind): Map<String, String> = buildMap {
        if (kind == LibraryKind.Audiobooks) put("format", "audiobook")
        when (scope) {
            // Left alone, the server also lists books it only knows of through a series or an author.
            LibraryScope.All -> if (kind.isBooks) put("want_status", "library_visible")
            LibraryScope.Owned -> put(if (kind.isBooks) "in_library" else "is_in_library", "true")
            LibraryScope.Wanted -> if (kind.isBooks) put("want_status", "active") else put("wanted", "true")
            LibraryScope.Returning -> put("status", "continuing")
            LibraryScope.Ended -> put("status", "ended")
        }
        genre?.let { put("genre", it) }
    }

    internal fun params(kind: LibraryKind): Map<String, String> = narrowing(kind) + buildMap {
        if (name.isNotEmpty()) put("search", name)
        if (sort != LibrarySort.Title) put("sort", sort.key)
    }
}
