package dev.kobbler.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.kobbler.app.data.Book
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.kobfocus.focusKey

@Composable
internal fun ReadingProgressDialog(book: Book, progress: Float, onDismiss: () -> Unit) {
    val colors = KobappTheme.colors
    val read = progress.coerceIn(0f, 1f)
    KobDialog(
        title = book.title,
        onDismiss = onDismiss,
        confirmButton = { KobButton("Close", onDismiss, modifier = Modifier.focusKey("progress.close")) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 60.dp, height = 90.dp).clip(KobappTheme.shapes.card).background(colors.elev2)) {
                if (!book.coverUrl.isNullOrBlank()) {
                    AsyncImage(book.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (book.author.isNotBlank()) {
                    Text(book.author, color = colors.textMd, style = KobappTheme.type.bodySm, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LinearProgressIndicator(
                    progress = { read },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(KobappTheme.shapes.pill),
                    color = colors.accBooks,
                    trackColor = colors.elev3,
                )
                Text(if (read > 0f) "${(read * 100).toInt()}% read" else "Not started", color = colors.textLo, style = KobappTheme.type.bodySm)
            }
        }
    }
}
