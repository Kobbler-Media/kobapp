package dev.kobbler.app.ui.detail

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties

/** Right past the last of a row stays there. Geometry found the page's buttons instead, above a row shorter than they are far in. */
fun Modifier.rowEndsHere(): Modifier = focusProperties {
    onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() }
}.focusGroup()
