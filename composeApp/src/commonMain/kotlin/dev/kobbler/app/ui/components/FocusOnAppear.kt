package dev.kobbler.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester

/**
 * A requester that takes focus as soon as what it is attached to can hold it, and again whenever
 * [key] changes. A dialog is its own window, and on desktop a remote's keys reach nothing in it
 * until something there is focused.
 */
@Composable
internal fun rememberFocusOnAppear(key: Any? = Unit): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(requester, key) { requester.focusOnceAttached() }
    return requester
}

/** For a row that an inline editor replaces while [editing]: takes focus back when the editor goes. */
@Composable
internal fun rememberFocusAfterEdit(editing: Boolean): FocusRequester {
    val row = remember { FocusRequester() }
    var edited by remember { mutableStateOf(false) }
    LaunchedEffect(editing) {
        if (editing) edited = true else if (edited) row.focusOnceAttached()
    }
    return row
}

// A dialog's content attaches a frame or more after it opens, and a requester with
// nothing attached yet neither throws nor focuses: only the result says it took.
private suspend fun FocusRequester.focusOnceAttached() {
    repeat(10) {
        if (runCatching { requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return
        withFrameNanos { }
    }
}
