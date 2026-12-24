package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LocalAuthState
import dev.kobbler.app.data.reordered
import dev.kobbler.app.data.withHidden
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.KobBackHeader
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.navigation.menuPages
import dev.kobbler.app.ui.safeBottomPadding
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.launch

@Composable
fun MenuScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
) {
    val auth = LocalAuthState.current
    val colors = KobappTheme.colors
    val dimens = KobappTheme.dimens
    val gutter = when (formFactor) {
        FormFactor.TV -> dimens.pageGutterTv
        FormFactor.Phone -> dimens.pageGutterPhone
        else -> dimens.pageGutter
    }
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    val save = { change: suspend () -> Boolean -> scope.launch { failed = !change() } }
    val pages = menuPages(auth.menu, auth.canWant)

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
                BrowseHeader(title = "Your menu", accent = colors.accSet, compact = formFactor == FormFactor.Phone)
            }
            Column(Modifier.padding(horizontal = gutter)) {
                Text(
                    "Hiding a section takes it out of your menu, Home, search and calendar on every device you use. Nobody else is affected.",
                    color = colors.textMd,
                    style = KobappTheme.type.bodySm,
                    modifier = Modifier.padding(vertical = dimens.s4),
                )
                if (failed) {
                    Text(
                        "Could not save your menu.",
                        color = colors.err,
                        style = KobappTheme.type.bodySm,
                        modifier = Modifier.padding(bottom = dimens.s4),
                    )
                }
                MenuRows(
                    pages = pages,
                    formFactor = formFactor,
                    onReorder = { ids -> save { auth.saveMenu(auth.menu.reordered(ids)) } },
                    onShow = { id, on -> save { auth.saveMenu(auth.menu.withHidden(id, !on)) } },
                )
                Spacer(Modifier.height(dimens.s4))
                KobButton(
                    text = "Back to default",
                    onClick = { save { auth.resetMenu() } },
                    modifier = Modifier.focusKey("menu-reset"),
                )
                Spacer(Modifier.height(dimens.s7))
            }
        }
    }
}
