package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.components.BackButtonGutter
import dev.kobbler.app.ui.components.BackButtonTop
import dev.kobbler.app.ui.components.KobBackButton
import dev.kobbler.app.ui.safeTopPadding

/** The way back, pinned over a scrolling title page. */
@Composable
internal fun DetailTopBar(scroll: PageScroll, formFactor: FormFactor, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .detailTopScrim(scroll)
            .safeTopPadding()
            .padding(start = BackButtonGutter(formFactor, gutterFor(formFactor)), top = BackButtonTop, bottom = 14.dp),
    ) {
        // Not on TV: nothing in the D-pad graph reaches this pinned bar, and the
        // remote's BACK already unwinds the detail destination.
        if (formFactor != FormFactor.TV) KobBackButton(onBack)
    }
}
