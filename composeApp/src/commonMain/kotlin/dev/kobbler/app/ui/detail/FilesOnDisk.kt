package dev.kobbler.app.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LibraryFile
import dev.kobbler.app.data.LibraryMedia
import dev.kobbler.app.ui.components.Async
import kotlinx.coroutines.CancellationException

/** The files behind a title; [path] is the one it plays, null when it has none. */
@Composable
internal fun rememberFilesOnDisk(media: LibraryMedia, id: String?, path: String?, api: KobblerApi): State<Async<List<LibraryFile>>> =
    produceState<Async<List<LibraryFile>>>(Async.Loading, id, path) {
        if (id == null || path == null) {
            value = Async.Ready(emptyList())
            return@produceState
        }
        value = try {
            Async.Ready(api.libraryFiles(media, id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Async.Error("Couldn't load the files", e)
        }
    }

internal fun Async<List<LibraryFile>>.summary(): String? =
    (this as? Async.Ready)?.value?.mapNotNull { it.about() }?.joinToString(", ")
