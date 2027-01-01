package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.TitleList
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.home.genreTiles
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val FILTERS = "/api/v1/admin/discover/new/filters"
private const val GENRES = """"genres":["Action","History","Reality","Western"]"""
private const val KINDS = """"genre_kinds":{"Action":["movie","tv"],"History":["movie"],"Reality":["tv"]}"""

class GenreKindsTest {
    @BeforeTest
    fun clear() = DataCache.clear()

    private fun choices(body: String): TitleChoices = serving(body) { api -> runBlocking { api.getTitleChoices() } }

    private fun <T> serving(body: String?, block: (KobblerApi) -> T): T =
        StubServer(if (body == null) emptyMap() else mapOf(FILTERS to { _ -> body })).use { block(KobblerApi(HttpClient(), it.url, "token")) }

    @Test
    fun `only genres the kind has are offered`() {
        val all = listOf("Action", "History", "Reality", "Western")
        for ((body, kind, offered) in listOf(
            Triple("{$GENRES,$KINDS}", TitleKind.All, all),
            Triple("{$GENRES,$KINDS}", TitleKind.Movies, listOf("Action", "History", "Western")),
            Triple("{$GENRES,$KINDS}", TitleKind.Shows, listOf("Action", "Reality", "Western")),
            Triple("{$GENRES}", TitleKind.Shows, all),
        )) {
            val choices = choices(body)
            assertEquals(offered, genreTiles(choices, kind).map { it.name }, "tiles, $kind")
            val field = commonFields(TitleFilter(TitleList.Popular, kind = kind), choices).first { it.title == "Genre" } as FilterField.Pick
            assertEquals(offered, field.choices.drop(1).map { it.label }, "filter, $kind")
        }
    }

    @Test
    fun `changing the kind lets go of a genre it does not have`() = serving("{$GENRES,$KINDS}") { api ->
        for ((genre, kept) in listOf("History" to null, "Action" to "Action", "Western" to "Western")) {
            val browse = DiscoverListBrowse(TitleFilter(TitleList.Popular, genre = genre))
            runBlocking { browse.loadChoices(api) }
            browse.narrow(browse.filter.copy(kind = TitleKind.Shows))
            assertEquals(kept, browse.filter.genre, genre)
        }
    }

    @Test
    fun `a list is called what it holds`() {
        for ((filter, title) in listOf(
            TitleFilter(TitleList.Popular) to "Popular movies and shows",
            TitleFilter(TitleList.Popular, kind = TitleKind.Movies) to "Popular movies",
            TitleFilter(TitleList.Popular, kind = TitleKind.Shows) to "Popular shows",
            TitleFilter(TitleList.Trending) to "Trending movies and shows",
            TitleFilter(TitleList.Upcoming, kind = TitleKind.Movies) to "Upcoming movies",
            TitleFilter(TitleList.New) to "New movies and shows",
            TitleFilter(TitleList.Popular, genre = "Comedy") to "Comedy",
            TitleFilter(TitleList.Popular, kind = TitleKind.Movies, genre = "Comedy") to "Comedy movies",
            TitleFilter(TitleList.New, kind = TitleKind.Shows, genre = "Drama") to "New releases · Drama shows",
            TitleFilter(TitleList.Everything) to "Discover",
        )) assertEquals(title, filter.title())
        assertEquals("HBO · Comedy shows", TitleFilter(TitleList.Popular, kind = TitleKind.Shows, genre = "Comedy").title("HBO"))
    }

    @Test
    fun `a network or studio is never called Popular`() {
        val network = TitleFilter(TitleList.Popular, kind = TitleKind.Shows, network = 49)
        val studio = TitleFilter(TitleList.Popular, kind = TitleKind.Movies, studio = 3)
        serving(null) { api ->
            for ((filter, heading) in listOf(network to "Network", studio to "Studio")) {
                val browse = DiscoverListBrowse(filter)
                assertEquals(heading, browse.heading(), "before the names are known")
                runBlocking { browse.loadChoices(api) }
                assertEquals(heading, browse.heading(), "after they failed to load")
            }
        }
        serving("""{$GENRES,"networks":[{"id":49,"name":"HBO"}],"studios":[{"id":3,"name":"Pixar"}]}""") { api ->
            runBlocking { DiscoverBrowse().loadChoices(api) }
            assertEquals("HBO", DiscoverListBrowse(network).heading(), "opened from a tile")
            assertEquals("Pixar", DiscoverListBrowse(studio).heading(), "opened from a tile")
        }
    }
}
