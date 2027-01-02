package dev.kobbler.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.DiscoverSearchResults
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.searchFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The wall is the server's own, so it is asked at nearly every letter; the rest wait for a pause in the typing. */
private const val WallPauseMs = 120L
private const val LatePauseMs = 300L

internal fun searchSources(scope: SearchScope, scopes: List<SearchScope>, narrowed: Boolean): Set<SearchSource> = buildSet {
    add(SearchSource.Wall)
    if (scope.videoTypes(scopes).isNotEmpty()) add(SearchSource.Videos)
    // Only films and shows have a genre, a score or a year.
    if (narrowed) return@buildSet
    if (scope.covers(SearchScope.Books) && SearchScope.Books in scopes) add(SearchSource.Books)
    if (SearchScope.LiveTv in scopes) add(SearchSource.Live)
    if (SearchScope.Iptv in scopes) add(SearchSource.Iptv)
}

private fun SearchScope.videoTypes(scopes: List<SearchScope>): Set<String> = when (narrows(scopes)) {
    TitleKind.All -> setOf("movie", "tv")
    TitleKind.Movies -> setOf("movie")
    TitleKind.Shows -> setOf("tv")
    null -> emptySet()
}

@Composable
internal fun LoadSearch(session: SearchSession, api: KobblerApi, key: SearchKey, scope: SearchScope, scopes: List<SearchScope>) {
    LaunchedEffect(key, scope, scopes) {
        if (key.query.isBlank()) return@LaunchedEffect session.clear()
        if (session.key != key) {
            delay(WallPauseMs)
            session.begin(key)
        }
        coroutineScope {
            searchSources(scope, scopes, key.narrow.narrows).filter(session::owes).forEach { source ->
                launch {
                    if (source != SearchSource.Wall) delay(LatePauseMs)
                    when (source) {
                        SearchSource.Wall -> loadWall(session, api, key)
                        SearchSource.Videos -> session.answer(source, api.searchDiscover(key.query, scope.videoTypes(scopes), key.narrow)) { it.movies.alternating(it.tvShows) }
                        SearchSource.Books -> session.answer(source, api.searchDiscover(key.query, setOf("book"))) { it.books }
                        SearchSource.Live -> session.answer(source, LateResults.Live(searchLive(api, key.query)))
                        SearchSource.Iptv -> session.answer(source, LateResults.Iptv(searchIptv(api, key.query)))
                    }
                }
            }
        }
    }
    LaunchedEffect(key.query.trim(), scope) {
        val wanted = key.query.trim() to scope
        if (session.suggestionsKey == wanted) return@LaunchedEffect
        if (session.suggestionsKey?.first?.isBlank() != wanted.first.isBlank()) session.suggestions = emptyList()
        delay(WallPauseMs)
        session.suggestions = fetchSuggestions(api, key.query, scope)
        session.suggestionsKey = wanted
    }
}

private suspend fun loadWall(session: SearchSession, api: KobblerApi, key: SearchKey) {
    val answer = try {
        Result.success(api.searchWall(key.query, key.narrow))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
    session.wall = answer.getOrNull()
    session.wallKey = key
    session.answer(SearchSource.Wall, failure = answer.exceptionOrNull()?.let { searchFailure(it as Exception, "Search isn't responding. Try again in a moment.") })
}

private fun SearchSession.answer(source: SearchSource, found: DiscoverSearchResults, titles: (DiscoverSearchResults) -> List<DiscoverItem>) =
    answer(source, LateResults.Titles(source, titles(found)), found.failures.values.distinct().joinToString("\n").ifEmpty { null })

/** Each source ranks only its own, so the best of both come before the rest of either. */
private fun <T> List<T>.alternating(other: List<T>): List<T> =
    (0 until maxOf(size, other.size)).flatMap { listOfNotNull(getOrNull(it), other.getOrNull(it)) }
