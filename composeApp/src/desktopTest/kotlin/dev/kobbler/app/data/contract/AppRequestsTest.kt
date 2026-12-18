package dev.kobbler.app.data.contract

import kotlin.test.Test
import kotlin.test.assertEquals

class AppRequestsTest {

    private fun requests(source: String) =
        appRequests(mapOf("Api.kt" to source.trimIndent())).map { "${it.method} ${it.path} :${it.line}" }

    @Test
    fun `the method comes from the call the path is passed to`() {
        val src = $$"""
            class Api {
                suspend fun movie(id: String) = decode<MovieDto>(get("/api/v1/admin/movies/$id"))
                suspend fun kids(id: String, allowed: Boolean) = patch("/api/v1/admin/movies/${id}", "{\"kids_override\":$allowed}")
                suspend fun token() = httpClient.post("${profile.apiUrl}/api/v1/admin/auth/player-token") { header("a", "b") }
                suspend fun next(id: String) = http.get(url("/api/v1/admin/tv/episodes/$id/next"))
                suspend fun seek(id: String) = post(
                    "/api/v1/admin/playback/sessions/$id/seek",
                    "{}",
                )
                fun health() = httpClient.get("$apiUrl/health")
            }
        """
        assertEquals(
            listOf(
                "GET /api/v1/admin/movies/{} :2",
                "PATCH /api/v1/admin/movies/{} :3",
                "POST /api/v1/admin/auth/player-token :4",
                "GET /api/v1/admin/tv/episodes/{}/next :5",
                "POST /api/v1/admin/playback/sessions/{}/seek :7",
                "GET /health :10",
            ),
            requests(src),
        )
    }

    @Test
    fun `queries are dropped and a buildString path takes the method its variable is sent with`() {
        val src = $$"""
            class Api {
                suspend fun shows(cursor: String?): Page {
                    val path = buildString {
                        append("/api/v1/admin/tv/shows?limit=50")
                        fun param(key: String, value: String) = append("&$key=$value")
                        if (cursor != null) param("cursor", cursor)
                    }
                    return decode(get(path))
                }
            }
        """
        assertEquals(listOf("GET /api/v1/admin/tv/shows :4"), requests(src))
    }

    @Test
    fun `a path held in a variable takes the method of each call it reaches`() {
        val src = $$"""
            class Api {
                suspend fun position(bookId: String) = quiet(null) {
                    val path = "/api/v1/admin/books/$bookId/reader-progress"
                    decode<Dto>(offline?.pendingWriteBody(owner, path) ?: get("$path?position=true"))
                }
                suspend fun probe(id: String) {
                    val url = "/api/v1/admin/playback/sessions/$id/thumbnails.vtt"
                    val resp = httpClient.head("$apiUrl$url")
                }
                suspend fun watchState(type: String, id: String) {
                    val path = if (type == "movie") "/api/v1/admin/movies/$id/watch-state" else "/api/v1/admin/tv/episodes/$id/watch-state"
                    decode<Dto>(get(path))
                }
            }
        """
        assertEquals(
            listOf(
                "GET /api/v1/admin/books/{}/reader-progress :3",
                "HEAD /api/v1/admin/playback/sessions/{}/thumbnails.vtt :7",
                "GET /api/v1/admin/movies/{}/watch-state :11",
                "GET /api/v1/admin/tv/episodes/{}/watch-state :11",
            ),
            requests(src),
        )
    }

    @Test
    fun `a path handed to a local helper takes the method the helper sends it with`() {
        val src = $$"""
            class Api {
                suspend fun movieGenres() = genres("/api/v1/admin/movies/genres")
                private suspend fun genres(path: String): List<Genre> =
                    decode<GenresResponse>(get(path)).genres
            }
        """
        assertEquals(listOf("GET /api/v1/admin/movies/genres :2"), requests(src))
    }

    @Test
    fun `a full URL handed out to a player or loader is a GET`() {
        val src = $$"""
            class Api {
                fun audio(bookId: String, fileId: String): String =
                    "$apiUrl/api/v1/admin/books/$bookId/audio/$fileId"
                fun asset(bookId: String, src: String): String =
                    "$apiUrl/api/v1/admin/books/$bookId/reader-pack/assets/" +
                        src.split('/').joinToString("/")
                fun cast(id: String) = withPlaybackToken("$apiUrl/api/v1/admin/tts/cast/$id/audio", token)
            }
        """
        assertEquals(
            listOf(
                "GET /api/v1/admin/books/{}/audio/{} :3",
                "GET /api/v1/admin/books/{}/reader-pack/assets/{} :5",
                "GET /api/v1/admin/tts/cast/{}/audio :7",
            ),
            requests(src),
        )
    }

    @Test
    fun `comments, prefixes, patterns and log text are not requests`() {
        val src = $$"""
            /** Body for `/api/v1/admin/tts/synthesize`. */
            private val PublicPaths = listOf(
                "/api/v1/admin/playback/sessions/",
            )
            private val WatchState = Regex("^/api/v1/admin/movies/([^/]+)/watch-state$")
            // saves through /api/v1/admin/me/display-name
            fun log(api: Api) = println("Endpoint: ${api.apiUrl}/api/v1/admin/iptv/sessions")
            fun c() = '"'
        """
        assertEquals(emptyList(), requests(src))
    }

    @Test
    fun `a path the extractor cannot place is reported as unresolved`() {
        val src = $$"""
            class Api {
                fun mystery(id: String) = remember("/api/v1/admin/movies/$id")
            }
        """
        assertEquals(listOf("? /api/v1/admin/movies/{} :2"), requests(src))
    }
}
