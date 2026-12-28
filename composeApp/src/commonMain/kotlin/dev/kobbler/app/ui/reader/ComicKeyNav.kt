package dev.kobbler.app.ui.reader

/**
 * A comic page is taller than the screen, so Up and Down scroll it, and OK is what brings up
 * the controls that a book reaches with them.
 */
internal fun comicKeyAction(key: ReaderKey, zone: ReaderZone, chromeVisible: Boolean, hasThumbnails: Boolean): ReaderKeyAction = when {
    key == ReaderKey.Back -> if (chromeVisible) ReaderKeyAction.FocusBody else ReaderKeyAction.Pass
    zone == ReaderZone.Body -> when (key) {
        ReaderKey.Left, ReaderKey.PageUp -> ReaderKeyAction.PrevPage
        ReaderKey.Right, ReaderKey.PageDown, ReaderKey.Space -> ReaderKeyAction.NextPage
        ReaderKey.Up -> ReaderKeyAction.ScrollUp
        ReaderKey.Down -> ReaderKeyAction.ScrollDown
        else -> when {
            chromeVisible -> ReaderKeyAction.FocusBody
            hasThumbnails -> ReaderKeyAction.FocusBottomBar
            else -> ReaderKeyAction.FocusTopBar
        }
    }
    zone == ReaderZone.TopBar && key == ReaderKey.Down ->
        if (hasThumbnails) ReaderKeyAction.FocusBottomBar else ReaderKeyAction.FocusBody
    zone == ReaderZone.BottomBar && key == ReaderKey.Up -> ReaderKeyAction.FocusTopBar
    else -> ReaderKeyAction.Pass
}
