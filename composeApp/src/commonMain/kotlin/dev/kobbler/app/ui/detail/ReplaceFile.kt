package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.ApiException
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryFile
import dev.kobbler.app.data.LibraryMedia
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.ChoiceRow
import dev.kobbler.app.ui.components.ConfirmDialog
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobButtonStyle
import dev.kobbler.app.ui.components.rememberFocusOnAppear
import dev.kobbler.app.ui.player.formatBytes
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Deleting a bad file and searching again, as the web's file list does. Held outside the menu
 * that starts it, like [KidsAccessState]: the menu is disposed on close and the dialogs outlive it.
 */
@Stable
internal class ReplaceFileState(
    private val media: LibraryMedia,
    private val id: String,
    private val api: KobblerApi,
    private val toast: ToastState,
    private val scope: CoroutineScope,
) {
    var choices by mutableStateOf<List<LibraryFile>>(emptyList())
        private set
    var confirming by mutableStateOf<LibraryFile?>(null)
        private set
    private var busy = false

    fun start() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val files = api.libraryFiles(media, id)
                when (files.size) {
                    0 -> toast.show("No file to replace")
                    1 -> confirming = files.single()
                    else -> choices = files
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toast.show("Couldn't load the files")
            } finally {
                busy = false
            }
        }
    }

    fun pick(file: LibraryFile) {
        choices = emptyList()
        confirming = file
    }

    fun confirm() {
        val file = confirming ?: return
        confirming = null
        if (busy) return
        busy = true
        scope.launch {
            try {
                api.replaceLibraryFile(file.media, id, file.id)
                toast.show("Replacement search started")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast.show((e as? ApiException)?.serverMessage ?: "Replace failed")
            } finally {
                busy = false
            }
        }
    }

    fun dismiss() {
        choices = emptyList()
        confirming = null
    }
}

/** Null for anyone the server would refuse: replacing deletes the file, which is admin work. */
@Composable
internal fun rememberReplaceFile(media: LibraryMedia, id: String?, api: KobblerApi?, toast: ToastState): ReplaceFileState? {
    val scope = rememberCoroutineScope()
    if (api == null || !api.canDelete || id == null) return null
    return remember(media, id, api) { ReplaceFileState(media, id, api, toast, scope) }
}

internal const val ReplaceFileLabel = "Replace file"
internal val ReplaceFileIcon = Icons.Outlined.FindReplace

internal fun replaceFileAction(state: ReplaceFileState) =
    RowAction(key = "replace", label = ReplaceFileLabel, icon = ReplaceFileIcon, onClick = state::start)

@Composable
internal fun ReplaceFileDialogs(state: ReplaceFileState, accent: Color) {
    val colors = KobappTheme.colors
    if (state.choices.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = state::dismiss,
            title = { Text("Which file?", color = colors.textHi, style = KobappTheme.type.h3) },
            text = {
                Column(Modifier.focusRequester(rememberFocusOnAppear())) {
                    state.choices.forEachIndexed { i, file ->
                        ChoiceRow(
                            label = file.releaseTitle ?: file.name,
                            detail = listOfNotNull(file.kind, file.sizeBytes?.takeIf { it > 0 }?.let(::formatBytes))
                                .joinToString(" · ").ifEmpty { null },
                            selected = false,
                            accent = accent,
                            focusKeyName = "replace.${file.id}",
                            preferredEntry = i == 0,
                            onClick = { state.pick(file) },
                        )
                    }
                }
            },
            confirmButton = {
                KobButton(onClick = state::dismiss, style = KobButtonStyle.Ghost, modifier = Modifier.focusKey("replace.cancel")) {
                    Text("Cancel", color = colors.textHi, style = KobappTheme.type.body)
                }
            },
            containerColor = colors.elev1,
            titleContentColor = colors.textHi,
            textContentColor = colors.textMd,
        )
    }
    if (state.confirming != null) {
        ConfirmDialog(
            title = ReplaceFileLabel,
            body = if (state.confirming?.media == LibraryMedia.Audiobook) {
                "Replace this audiobook? All of its files will be deleted and a new search started."
            } else {
                "Replace this file? The current file will be deleted and a new search started."
            },
            confirmLabel = "Replace",
            danger = true,
            onConfirm = state::confirm,
            onDismiss = state::dismiss,
        )
    }
}
