package dev.kobbler.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BookShelf(val id: String, val name: String, @SerialName("book_count") val bookCount: Int = 0)

@Serializable
internal data class BookShelvesDto(val items: List<BookShelf> = emptyList())

internal const val FinishedStatus = "finished"

@Serializable
internal data class BookReadingDto(val status: String? = null)
