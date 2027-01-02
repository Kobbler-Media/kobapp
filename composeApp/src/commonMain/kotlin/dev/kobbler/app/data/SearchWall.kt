package dev.kobbler.app.data

import kotlinx.serialization.Serializable

/** One entry of a search's ranked answer: something the library holds, or a title known from elsewhere. */
sealed interface WallItem {
    data class Library(val hit: SearchHitDto) : WallItem
    data class Known(val item: DiscoverItem) : WallItem
}

@Serializable
internal data class WallResponseDto(val items: List<WallEntryDto> = emptyList())

@Serializable
internal data class WallEntryDto(val hit: SearchHitDto? = null, val item: DiscoverItemDto? = null) {
    fun toWallItem(base: String): WallItem? =
        hit?.let(WallItem::Library) ?: item?.let { WallItem.Known(it.toDiscoverItem(base)) }
}
