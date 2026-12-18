package dev.kobbler.app.data

import androidx.compose.runtime.Immutable

/** Which copy of a title is on disk: [name] is its release, or its file name when that is unknown. */
@Immutable
data class FileCopy(val name: String, val quality: String?, val sizeBytes: Long?)
