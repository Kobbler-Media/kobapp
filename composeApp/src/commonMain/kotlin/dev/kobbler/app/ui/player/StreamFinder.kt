package dev.kobbler.app.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.StreamSearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/** What a page knows about streaming its title while, and after, it looks for streams. */
enum class StreamOutlook { Finding, Ready, None, Failed }

/** Whether Play has nothing to play yet. A failed search leaves it: pressing it asks again. */
internal val StreamOutlook.waiting get() = this == StreamOutlook.Finding || this == StreamOutlook.None

/** Searches for streams once per title: the page's button, a press on it and the list all read the same answer. */
@Stable
internal class StreamFinder<K>(private val scope: CoroutineScope, private val search: suspend (K) -> StreamSearchResult) {
    private class Asked(val found: Deferred<StreamSearchResult>) {
        var result by mutableStateOf<StreamSearchResult?>(null)
    }

    private val asked = mutableStateMapOf<K, Asked>()

    /** A search that failed is asked again; so is any with [again]. */
    fun find(key: K, again: Boolean = false): Deferred<StreamSearchResult> {
        asked[key]?.takeUnless { again || it.result?.failed == true }?.let { return it.found }
        lateinit var ask: Asked
        val found = scope.async(start = CoroutineStart.LAZY) {
            val result = try {
                search(key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                StreamSearchResult(emptyList(), listOf("Search failed"))
            }
            result.also { ask.result = it }
        }
        ask = Asked(found)
        asked[key] = ask
        found.start()
        return found
    }

    fun result(key: K): StreamSearchResult? = asked[key]?.result

    fun change(key: K, change: (StreamSearchResult?) -> StreamSearchResult?) {
        asked[key]?.let { it.result = change(it.result) }
    }

    /** Null while nobody has asked. */
    fun outlook(key: K): StreamOutlook? {
        val ask = asked[key] ?: return null
        val result = ask.result ?: return StreamOutlook.Finding
        return when {
            result.options.isNotEmpty() -> StreamOutlook.Ready
            result.failed -> StreamOutlook.Failed
            else -> StreamOutlook.None
        }
    }
}

private val StreamSearchResult.failed get() = options.isEmpty() && errors.isNotEmpty()
