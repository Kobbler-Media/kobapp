package dev.kobbler.app.ui.detail

import dev.kobbler.app.data.FileCopy
import dev.kobbler.app.ui.player.formatBytes

internal fun FileCopy.line(): String =
    listOfNotNull(name, quality, sizeBytes?.takeIf { it > 0 }?.let(::formatBytes)).joinToString(" · ")
