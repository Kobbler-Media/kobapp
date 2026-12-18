package dev.kobbler.app.data

import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

class WantedItemsRouteTest {
    private val items = """{"items":[
        {"kind":"tv_season","id":"s2","title":"Dark","art_url":"/api/v1/admin/tv/seasons/s2/poster","want_status":"wanted","has_file":false,"updated_at":"2026-12-18T00:00:00Z","show_id":"show1","season_identifier":"2","is_special":false,"episodes":3,"season_episodes":10},
        {"kind":"tv_season","id":"s0","title":"Dark","art_url":null,"want_status":"downloading","has_file":false,"updated_at":"2026-12-17T00:00:00Z","show_id":"show1","season_identifier":"0","is_special":true,"episodes":1,"season_episodes":1},
        {"kind":"movie","id":"m1","title":"Heat","art_url":null,"want_status":"wanted","has_file":true,"updated_at":"2026-12-16T00:00:00Z","year":1995},
        {"kind":"book","id":"b1","title":"Dune","art_url":null,"want_status":"search_failed","has_file":false,"updated_at":"2026-12-15T00:00:00Z","author":"Frank Herbert","series":"Dune"}
    ]}"""

    @Test
    fun `the wanted list is one request with seasons, upgrades and books`() {
        val paths = CopyOnWriteArrayList<String>()
        StubServer(mapOf("/api/v1/admin/wanted/items" to { ex -> paths += ex.requestURI.path; items })).use { stub ->
            val got = runBlocking { KobblerApi(HttpClient(), stub.url, "token").getWantedItems() }
            assertEquals(listOf("/api/v1/admin/wanted/items"), paths.toList())
            assertEquals(
                listOf(
                    WantedItem(WantedKind.TvSeason, "s2", "Dark", "Season 2 · 3 of 10 episodes", "${stub.url}/api/v1/admin/tv/seasons/s2/poster", "wanted", hasFile = false, showId = "show1"),
                    WantedItem(WantedKind.TvSeason, "s0", "Dark", "Specials · 1 episode", "", "downloading", hasFile = false, showId = "show1"),
                    WantedItem(WantedKind.Movie, "m1", "Heat", "1995", "", "wanted", hasFile = true),
                    WantedItem(WantedKind.Book, "b1", "Dune", "Frank Herbert · Dune", "", "search_failed", hasFile = false),
                ),
                got,
            )
        }
    }

    @Test
    fun `a bulk action posts kind and id per item and reads back each outcome`() {
        val reply = """{"done":1,"skipped":0,"failed":1,"results":[{"kind":"movie","id":"m1","outcome":"done"},{"kind":"tv_season","id":"s2","outcome":"failed","error":"Kobload error"}]}"""
        StubServer(mapOf("/api/v1/admin/wanted/bulk" to { _ -> reply })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            val film = WantedItem(WantedKind.Movie, "m1", "Heat", "", "", "wanted", hasFile = false)
            val season = WantedItem(WantedKind.TvSeason, "s2", "Dark", "", "", "wanted", hasFile = false, showId = "show1")
            val result = runBlocking { api.bulkWanted(WantedAction.Unwant, listOf(film, season)) }
            assertEquals(
                """{"action":"unwant","items":[{"kind":"movie","id":"m1"},{"kind":"tv_season","id":"s2"}]}""",
                stub.requestBodies["/api/v1/admin/wanted/bulk"],
            )
            assertEquals(WantedBulkOutcome("tv_season", "s2", "failed", "Kobload error"), result.results.last())
            assertEquals(1, result.failed)
        }
    }
}
