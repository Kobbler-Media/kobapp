package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.RatedKind
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.detail.tvshow.IconBtn
import dev.kobbler.app.ui.offline.rememberOnline
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val MaxStars = 5

/** The viewer's own stars. Held outside the row's overflow menu, whose content goes when it closes. */
@Stable
internal class MyRatingState(
    private val api: KobblerApi,
    private val kind: RatedKind,
    private val id: String,
    private val toast: ToastState,
    private val scope: CoroutineScope,
) {
    var stars by mutableStateOf<Int?>(null)
        private set
    var picking by mutableStateOf(false)
    private var touched = false

    suspend fun load() {
        val saved = try {
            api.getMyRating(kind, id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (!touched) stars = saved
    }

    fun rate(next: Int?) {
        picking = false
        if (next == stars) return
        val previous = stars
        touched = true
        stars = next
        scope.launch {
            try {
                api.setMyRating(kind, id, next)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                stars = previous
                toast.show("Couldn't save your rating")
            }
        }
    }
}

@Composable
internal fun rememberMyRating(kind: RatedKind, id: String?, api: KobblerApi?, toast: ToastState): MyRatingState? {
    val scope = rememberCoroutineScope()
    if (api == null || id == null || !rememberOnline()) return null
    val state = remember(api, kind, id) { MyRatingState(api, kind, id, toast, scope) }
    LaunchedEffect(state) { state.load() }
    return state
}

internal fun rateAction(state: MyRatingState) = RowAction(
    key = "rate",
    label = state.stars?.let { "You gave it $it of $MaxStars" } ?: "Rate",
    icon = if (state.stars != null) Icons.Outlined.Star else Icons.Outlined.StarBorder,
    onClick = { state.picking = true },
    selected = state.stars != null,
)

@Composable
internal fun MyRatingDialog(state: MyRatingState, title: String, accent: Color) {
    if (!state.picking) return
    val colors = KobappTheme.colors
    val given = state.stars
    AlertDialog(
        onDismissRequest = { state.picking = false },
        title = { Text("Rate $title", color = colors.textHi, style = KobappTheme.type.h3) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (n in 1..MaxStars) {
                    IconBtn(
                        icon = if (n <= (given ?: 0)) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        description = if (n == 1) "1 star" else "$n stars",
                        focusKey = "rate.$n",
                        tint = if (n <= (given ?: 0)) accent else colors.textMd,
                        onClick = { state.rate(n) },
                        preferredEntry = n == (given ?: 1),
                    )
                }
            }
        },
        confirmButton = {
            KobButton(text = "Cancel", onClick = { state.picking = false }, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("rate.cancel"))
        },
        dismissButton = if (given == null) null else {
            { KobButton(text = "Clear rating", onClick = { state.rate(null) }, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("rate.clear")) }
        },
        containerColor = colors.elev1,
        titleContentColor = colors.textHi,
        textContentColor = colors.textMd,
    )
}
