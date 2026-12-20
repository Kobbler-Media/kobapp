package dev.kobbler.app.data.contract

import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiContractTest {

    private val kobbler = System.getProperty("kobbler.src")?.let(::File)

    private val appSources = File("src").listFiles { dir -> dir.name.endsWith("Main") }.orEmpty()
        .flatMap { root -> root.walkTopDown().filter { it.extension == "kt" }.toList() }
        .associate { it.path to it.readText() }

    private val requests = appRequests(appSources)

    @Test
    fun `every request kobapp makes is a route kobbler registers`() {
        assumeTrue(
            "kobbler checkout not found beside kobapp (kobbler.src, set in composeApp/build.gradle.kts): skipping",
            kobbler != null,
        )
        val sources = listOf(kobbler!!.resolve("api/src")) + kobbler.resolve("crates").listFiles().orEmpty().map { it.resolve("src") }
        val routes = backendRoutes(sources.flatMap { it.walkTopDown() }.filter { it.extension == "rs" }.map { it.readText() })
        assertTrue(routes.size > 400, "only ${routes.size} routes parsed from $kobbler")
        assertTrue(requests.size > 150, "only ${requests.size} requests found in ${File("src").absolutePath}")

        val unmatched = requests.filter { req ->
            req.method != UNRESOLVED && routes.none { it.matches(req.method, normalisedPath(req.path)) }
        }
        assertEquals(emptyList(), unmatched.map(::describe), "kobapp calls routes kobbler does not register")
    }

    @Test
    fun `every request path in kobapp resolves to a method`() {
        assertEquals(emptyList(), requests.filter { it.method == UNRESOLVED }.map(::describe))
    }

    private val AppRequest.key get() = "$method $path"

    private fun describe(req: AppRequest) = "${req.method} ${req.path}  (${req.file}:${req.line})"
}
