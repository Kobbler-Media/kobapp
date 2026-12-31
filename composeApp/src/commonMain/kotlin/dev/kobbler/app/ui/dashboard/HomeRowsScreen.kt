package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.kobbler.app.data.HomeRowSetting
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.AsyncContent
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.KobBackHeader
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.safeBottomPadding
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun HomeRowsScreen(api: KobblerApi, onBack: () -> Unit, modifier: Modifier = Modifier, formFactor: FormFactor = FormFactor.Desktop) {
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    val gutter = when (formFactor) {
        FormFactor.TV -> dimens.pageGutterTv
        FormFactor.Phone -> dimens.pageGutterPhone
        else -> dimens.pageGutter
    }
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<Async<List<HomeRowSetting>>>(Async.Loading) }
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }

    suspend fun attempt(what: suspend () -> List<HomeRowSetting>): Boolean = try {
        rows = Async.Ready(what())
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
    LaunchedEffect(attempt) { if (!attempt { api.getHomeRows() }) rows = Async.Error("Couldn't load the rows") }

    fun save(next: List<HomeRowSetting>) {
        val before = rows
        if (next.isNotEmpty()) rows = Async.Ready(next)
        scope.launch {
            failed = !attempt { api.setHomeRows(next) }
            if (failed) rows = before
        }
    }

    FocusEdgeSlack {
        Column(
            modifier
                .fillMaxSize()
                .background(colors.bg)
                .verticalScroll(rememberScrollState())
                .safeTopPadding()
                .safeBottomPadding(),
        ) {
            KobBackHeader(onBack = onBack, formFactor = formFactor, pageGutter = gutter) {
                BrowseHeader(title = "Home rows", accent = colors.accSet, compact = formFactor == FormFactor.Phone)
            }
            AsyncContent(rows, skeleton = {}, onRetry = { attempt++ }) { shown ->
                Column(Modifier.padding(horizontal = gutter)) {
                    Text(
                        "The rows of films and shows on Home that aren't from your library, for everyone. To add one, open Popular, Trending or New releases, filter it and choose Add to Home.",
                        color = colors.textMd,
                        style = KobappTheme.type.bodySm,
                        modifier = Modifier.padding(vertical = dimens.s4),
                    )
                    if (failed) {
                        Text("Could not save the rows.", color = colors.err, style = KobappTheme.type.bodySm, modifier = Modifier.padding(bottom = dimens.s4))
                    }
                    ArrangeRows(
                        rows = shown.map { row ->
                            ArrangedRow(
                                id = row.id.orEmpty(),
                                title = row.title,
                                hidden = row.hidden,
                                onRemove = { save(shown - row) }.takeIf { row.custom },
                            )
                        },
                        formFactor = formFactor,
                        onReorder = { ids -> save(ids.mapNotNull { id -> shown.find { it.id == id } }) },
                        onShow = { id, on -> save(shown.map { if (it.id == id) it.copy(hidden = !on) else it }) },
                    )
                    Spacer(Modifier.height(dimens.s4))
                    KobButton(text = "Back to default", onClick = { save(emptyList()) }, modifier = Modifier.focusKey("rows-reset"))
                    Spacer(Modifier.height(dimens.s7))
                }
            }
        }
    }
}
