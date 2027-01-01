package dev.kobbler.app.ui.detail

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.kobbler.app.data.Book
import dev.kobbler.app.data.BookShelf
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.ChoiceList
import dev.kobbler.app.ui.components.ChoiceRow
import dev.kobbler.app.ui.components.KobButton
import dev.kobbler.app.ui.components.KobDialog
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.ui.dashboard.FilterText
import dev.kobbler.kobfocus.LocalFocusScope
import dev.kobbler.kobfocus.focusKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Stable
internal class ShelfPicker(
    private val api: KobblerApi,
    private val toast: ToastState,
    private val put: (name: String, shelfId: suspend () -> String) -> Unit,
) {
    var open by mutableStateOf(false)
    var shelves by mutableStateOf<List<BookShelf>?>(null)
        private set

    suspend fun load() {
        shelves = try {
            api.getShelves()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            open = false
            toast.show("Could not load your shelves")
            null
        }
    }

    fun add(shelf: BookShelf) = pick(shelf.name) { shelf.id }

    fun addToNew(name: String) = pick(name) { api.createShelf(name) }

    private fun pick(name: String, shelfId: suspend () -> String) {
        open = false
        put(name, shelfId)
    }
}

@Composable
internal fun rememberShelfPicker(book: Book, api: KobblerApi, toast: ToastState): ShelfPicker {
    val scope = rememberCoroutineScope()
    return remember(book.id, api) {
        ShelfPicker(api, toast) { name, shelfId ->
            scope.launch {
                try {
                    api.addToShelf(shelfId(), book.id)
                    toast.show("Added to $name")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    toast.show("Could not add it to $name")
                }
            }
        }
    }
}

internal fun shelfAction(picker: ShelfPicker) = RowAction("shelf", "Add to shelf", Lucide.ListPlus, { picker.open = true }, caption = "Shelf")

internal fun finishedAction(finish: Boolean, onClick: () -> Unit) = RowAction(
    key = "finished",
    label = if (finish) "Mark as finished" else "Mark as not read",
    icon = if (finish) Lucide.Check else Lucide.RotateCcw,
    onClick = onClick,
    caption = if (finish) "Finished" else "Not read",
)

@Composable
internal fun ShelfDialog(picker: ShelfPicker, accent: Color) {
    if (!picker.open) return
    val colors = KobappTheme.colors
    val dismiss = { picker.open = false }
    var name by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(picker) { picker.load() }
    val create = { name?.trim()?.takeIf { it.isNotEmpty() }?.let(picker::addToNew) ?: Unit }
    KobDialog(
        title = if (name == null) "Add to shelf" else "New shelf",
        onDismiss = dismiss,
        confirmButton = {
            if (name != null) KobButton(text = "Add", onClick = create, enabled = !name.isNullOrBlank(), modifier = Modifier.focusKey("shelf.add"))
        },
        dismissButton = { KobButton(text = "Cancel", onClick = dismiss, modifier = Modifier.focusKey("shelf.cancel")) },
    ) {
        val typed = name
        val shelves = picker.shelves
        val focus = LocalFocusScope.current
        LaunchedEffect(shelves == null, typed == null) { focus.focusFirst() }
        when {
            typed != null -> {
                FilterText(typed, "Name", onDone = create) { name = it }
            }
            shelves == null -> Text("Loading…", color = colors.textLo, style = KobappTheme.type.body)
            else -> ChoiceList {
                shelves.forEachIndexed { i, shelf ->
                    ChoiceRow(
                        label = shelf.name,
                        detail = if (shelf.bookCount == 1) "1 book" else "${shelf.bookCount} books",
                        selected = false,
                        accent = accent,
                        focusKeyName = "shelf.${shelf.id}",
                        onClick = { picker.add(shelf) },
                        preferredEntry = i == 0,
                    )
                }
                ChoiceRow("New shelf", null, selected = false, accent = accent, focusKeyName = "shelf.new", onClick = { name = "" }, preferredEntry = shelves.isEmpty(), icon = Lucide.Plus)
            }
        }
    }
}
