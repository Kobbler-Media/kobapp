package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.RefreshOnEvents
import kotlinx.coroutines.CancellationException

/** What the server is doing behind the pages the account leads to. */
@Immutable
internal data class Busy(val downloads: Int = 0, val jobs: Int = 0) {
    val downloadsNote: String? get() = downloads.takeIf { it > 0 }?.let { "$it active" }
    val jobsNote: String? get() = jobs.takeIf { it > 0 }?.let { "$it running" }
}

private val Moves = setOf("kobload_download_created", "kobload_download_updated", "job", "jobs_resync")

/** Only for whoever [manages]: nobody else may ask. */
@Composable
internal fun rememberBusy(api: KobblerApi, manages: Boolean): Busy {
    var busy by remember(api) { mutableStateOf(Busy()) }
    var moves by remember { mutableIntStateOf(0) }
    if (!manages) return busy
    LaunchedEffect(api, moves) {
        // A count that fails to load keeps its last value; the next event asks again.
        suspend fun ask(what: suspend () -> Unit) = try {
            what()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        ask { busy = busy.copy(downloads = api.getLibraryStats().downloadsActive) }
        ask { busy = busy.copy(jobs = api.getRunningJobsCount()) }
    }
    RefreshOnEvents(api, key = api, matches = { it.kind in Moves }, onRefresh = { moves++ })
    return busy
}

/** Something going on behind an entry. */
@Composable
internal fun NoteBadge(text: String) {
    val action = KobappTheme.colors.action
    Text(
        text,
        style = KobappTheme.type.caption.copy(fontWeight = FontWeight.SemiBold),
        color = action,
        modifier = Modifier.background(action.copy(alpha = 0.18f), KobappTheme.shapes.pill).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
