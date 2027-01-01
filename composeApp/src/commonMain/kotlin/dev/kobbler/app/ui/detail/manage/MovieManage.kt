package dev.kobbler.app.ui.detail.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.LibraryFile
import dev.kobbler.app.data.Movie
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.detail.KidsAccessState
import dev.kobbler.app.ui.detail.ReplaceFileState
import dev.kobbler.app.ui.detail.about

/** What whoever looks after the library does with a film, kept apart from watching it. */
@Composable
internal fun MovieManage(
    movie: Movie,
    wanted: Boolean,
    onWant: (Boolean) -> Unit,
    kids: KidsAccessState?,
    replace: ReplaceFileState?,
    files: Async<List<LibraryFile>>,
    modifier: Modifier = Modifier,
) {
    ManageGrid(modifier) {
        if (movie.filePath == null) ManageCard("Wanted") {
            ManageNote(if (wanted) "Kobbler is looking for it" else "Not wanted")
            ManageButtons { ManageButton("want", if (wanted) "Remove from Wanted" else "Add to Wanted", { onWant(!wanted) }) }
        }
        ManageCard("Files") {
            when (files) {
                is Async.Ready -> if (files.value.isEmpty()) ManageNote("No files on disk") else files.value.forEach { FileLine(it, replace) }
                is Async.Error -> ManageNote(files.message)
                Async.Loading -> ManageNote("Loading…")
            }
        }
        if (kids != null) KidsCard(kids)
    }
}

@Composable
private fun FileLine(file: LibraryFile, replace: ReplaceFileState?) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(file.releaseTitle ?: file.name, style = KobappTheme.type.bodySm, color = KobappTheme.colors.textHi)
    file.about()?.let { Text(it, style = KobappTheme.type.caption, color = KobappTheme.colors.textLo) }
    if (replace != null) Box(Modifier.padding(top = 6.dp)) { ManageButton("replace.${file.id}", "Replace…", { replace.pick(file) }) }
}
