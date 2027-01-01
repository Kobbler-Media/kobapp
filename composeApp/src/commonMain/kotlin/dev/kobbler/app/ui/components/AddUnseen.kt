package dev.kobbler.app.ui.components

/** Adds the rows not held yet. Pages overlap when a list shifts between two requests, and a lazy list crashes on a key met twice. */
internal fun <T> MutableList<T>.addUnseen(page: List<T>, at: Int = size, key: (T) -> Any) {
    val held = mapTo(mutableSetOf(), key)
    addAll(at, page.filter { held.add(key(it)) })
}
