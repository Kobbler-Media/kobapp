package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.IconBtn
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.offline.rememberOnline
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal const val MaxStars = 5

/** The viewer's own stars. Held outside the row's overflow menu, whose content goes when it closes. */
@Stable
internal class MyRatingState(
    private val scope: CoroutineScope,
    private val saved: suspend () -> Int?,
    /** False when it did not save, which the viewer has then been told. */
    private val save: suspend (Int?) -> Boolean,
) {
    var stars by mutableStateOf<Int?>(null)
        private set
    var picking by mutableStateOf(false)
    private var touched = false

    suspend fun load() {
        val found = saved()
        if (!touched) stars = found
    }

    fun rate(next: Int?) {
        picking = false
        if (next == stars) return
        val previous = stars
        touched = true
        stars = next
        scope.launch { if (!save(next)) stars = previous }
    }
}

internal fun libraryRating(api: KobblerApi, kind: RatedKind, id: String, toast: ToastState, scope: CoroutineScope) = MyRatingState(
    scope = scope,
    saved = {
        try {
            api.getMyRating(kind, id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    },
    save = { stars ->
        try {
            api.setMyRating(kind, id, stars)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            toast.show("Couldn't save your rating")
            false
        }
    },
)

@Composable
internal fun rememberMyRating(kind: RatedKind, id: String?, api: KobblerApi?, toast: ToastState): MyRatingState? {
    val scope = rememberCoroutineScope()
    if (api == null || id == null || !rememberOnline()) return null
    val state = remember(api, kind, id) { libraryRating(api, kind, id, toast, scope) }
    LaunchedEffect(state) { state.load() }
    return state
}

internal fun rateAction(state: MyRatingState) = RowAction(
    key = "rate",
    label = state.stars?.let { "You gave it $it of $MaxStars" } ?: "Rate",
    icon = if (state.stars != null) Lucide.StarFilled else Lucide.Star,
    onClick = { state.picking = true },
    selected = state.stars != null,
    tucked = true,
)

@Composable
internal fun MyRatingDialog(state: MyRatingState, title: String) {
    if (!state.picking) return
    val colors = KobappTheme.colors
    val given = state.stars
    KobDialog(
        title = "Rate $title",
        onDismiss = { state.picking = false },
        confirmButton = {
            KobButton(text = "Cancel", onClick = { state.picking = false }, modifier = Modifier.focusKey("rate.cancel"))
        },
        dismissButton = if (given == null) null else {
            { KobButton(text = "Clear rating", onClick = { state.rate(null) }, modifier = Modifier.focusKey("rate.clear")) }
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 1..MaxStars) {
                IconBtn(
                    icon = if (n <= (given ?: 0)) Lucide.StarFilled else Lucide.Star,
                    description = if (n == 1) "1 star" else "$n stars",
                    focusKey = "rate.$n",
                    tint = if (n <= (given ?: 0)) colors.action else colors.textMd,
                    onClick = { state.rate(n) },
                    preferredEntry = n == (given ?: 1),
                )
            }
        }
    }
}
