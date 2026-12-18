package dev.kobbler.app.data.contract

import kotlin.test.Test
import kotlin.test.assertEquals

class BackendRoutesTest {

    private val router = """
        pub const ART_ROUTE: &str = "/api/v1/discover/art";
        pub fn create_router(state: AppState) -> Router {
            Router::new()
                .route("/health", get(health::health))
                .route(
                    "/api/v1/admin/movies/{id}",
                    get(movie_routes::get_movie).patch(movie_routes::update_movie),
                )
                // .route("/api/v1/admin/retired", get(admin::retired))
                .route(discover_art::ART_ROUTE, get(discover_art::serve))
                .route("/api/v1/admin/playback/sessions/{id}/segments/{*path}", get(serve_segment))
                .nest("/api/v1/admin/sync", sync_routes::routes())
        }
    """.trimIndent()

    private val nested = """
        pub fn routes() -> Router<AppState> {
            Router::new()
                .route("/books/{book_id}/links/{provider}", post(link_book))
        }
    """.trimIndent()

    private val routes = backendRoutes(listOf(router, nested))

    private fun registered(method: String, path: String) = routes.any { it.matches(method, normalisedPath(path)) }

    @Test
    fun `absolute routes register each chained method`() {
        assertEquals(true, registered("GET", "/api/v1/admin/movies/{}"))
        assertEquals(true, registered("PATCH", "/api/v1/admin/movies/{}"))
        assertEquals(false, registered("DELETE", "/api/v1/admin/movies/{}"))
        assertEquals(true, registered("GET", "/health"))
    }

    @Test
    fun `a route named by a constant resolves the constant`() {
        assertEquals(true, registered("GET", "/api/v1/discover/art"))
    }

    @Test
    fun `commented out routes are not registered`() {
        assertEquals(false, registered("GET", "/api/v1/admin/retired"))
    }

    @Test
    fun `nested routes take the nest prefix`() {
        assertEquals(true, registered("POST", "/api/v1/admin/sync/books/{}/links/{}"))
        assertEquals(false, registered("POST", "/api/v1/admin/sync/books/{}/links"))
    }

    @Test
    fun `a wildcard matches the rest of the path`() {
        assertEquals(true, registered("GET", "/api/v1/admin/playback/sessions/{}/segments/a/b.ts"))
    }

    @Test
    fun `an app placeholder matches a literal backend segment`() {
        assertEquals(true, registered("GET", "/api/v1/admin/{}/{}"))
        assertEquals(false, registered("GET", "/api/v1/admin/{}/{}/nope"))
    }

    @Test
    fun `a HEAD request is served by a GET route`() {
        assertEquals(true, registered("HEAD", "/api/v1/admin/movies/{}"))
    }
}
