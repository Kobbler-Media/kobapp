package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.ui.components.SheetWindow

// Under this a picture across the sheet leaves no room for what can be done with the show.
private val ShortWindow = 480.dp

/** A show over the guide: its picture, what it is, what can be done with it, and [more] after that. */
@Composable
internal fun ShowSheet(
    onDismiss: () -> Unit,
    art: String?,
    actions: (@Composable () -> Unit)?,
    more: @Composable ColumnScope.() -> Unit = {},
    about: @Composable ColumnScope.() -> Unit,
) = SheetWindow(onDismiss) { height ->
    if (height >= ShortWindow) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (art != null) AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9))
            PanelBody {
                about()
                if (actions != null) PanelActions(actions)
                more()
            }
        }
    } else {
        Column {
            Row(Modifier.weight(1f, fill = false)) {
                if (art != null) AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.padding(start = 18.dp, top = 16.dp).width(190.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    PanelBody {
                        about()
                        more()
                    }
                }
            }
            if (actions != null) Box(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp)) { PanelActions(actions) }
        }
    }
}
