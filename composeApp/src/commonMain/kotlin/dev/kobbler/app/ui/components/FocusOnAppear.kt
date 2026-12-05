package dev.kobbler.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester

/**
 * A requester that takes focus as soon as what it is attached to can hold it. A dialog is its own
 * window, and on desktop a remote's keys reach nothing in it until something there is focused.
 */
@Composable
internal fun rememberFocusOnAppear(): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(requester) {
        // A dialog's content attaches a frame or more after it opens, and a requester with
        // nothing attached yet neither throws nor focuses: only the result says it took.
        repeat(10) {
            if (runCatching { requester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    return requester
}
