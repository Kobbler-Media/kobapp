package dev.kobbler.app.ui.player

import dev.kobbler.app.data.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Writes that keep trying until they land, one per key: a newer write for a key replaces
 * whatever was still retrying for it, since only the latest place is worth having.
 */
internal class PendingSaves(
    private val scope: CoroutineScope,
    private val backoff: (attempt: Int) -> Duration = { (5.seconds * (1 shl it.coerceAtMost(6))).coerceAtMost(5.minutes) },
) {
    private val latest = MutableStateFlow(emptyMap<String, Any>())

    /** Returns once the first attempt is over; a caller cancelled before then leaves the write running. */
    suspend fun save(key: String, write: suspend () -> Unit) {
        val mine = Any()
        latest.update { it + (key to mine) }
        val firstAttempt = CompletableDeferred<Unit>()
        scope.launch {
            var attempt = 0
            while (!landed(write)) {
                firstAttempt.complete(Unit)
                delay(backoff(attempt++))
                if (latest.value[key] !== mine) break
            }
            firstAttempt.complete(Unit)
            release(key, mine)
        }
        firstAttempt.await()
    }

    fun supersede(key: String) = latest.update { it - key }

    private fun release(key: String, mine: Any) = latest.update { if (it[key] === mine) it - key else it }

    private suspend fun landed(write: suspend () -> Unit): Boolean = try {
        write()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        !e.retryable
    } catch (_: Exception) {
        false
    }

    private val ApiException.retryable: Boolean
        get() = statusCode !in 400..499 || statusCode == 408 || statusCode == 429
}

internal val ProgressSaves = PendingSaves(ProgressSaveScope)
