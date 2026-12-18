package dev.kobbler.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class WantedAction(val wire: String) { Search("search"), Unwant("unwant"), Cancel("cancel") }

@Serializable
data class WantedBulkOutcome(
    val kind: String,
    val id: String,
    val outcome: String,
    val error: String? = null,
)

@Serializable
data class WantedBulkResponse(
    val done: Int,
    val skipped: Int,
    val failed: Int,
    val results: List<WantedBulkOutcome>,
)

@Serializable
internal data class WantedItemsResponse(val items: List<WantedEntryDto>)

@Serializable
internal data class WantedEntryDto(
    val kind: String,
    val id: String,
    val title: String,
    @SerialName("art_url") val artUrl: String? = null,
    @SerialName("want_status") val wantStatus: String,
    @SerialName("has_file") val hasFile: Boolean = false,
    val year: Int? = null,
    val author: String? = null,
    val series: String? = null,
    @SerialName("show_id") val showId: String? = null,
    @SerialName("season_identifier") val seasonIdentifier: String? = null,
    @SerialName("is_special") val isSpecial: Boolean? = null,
    val episodes: Int? = null,
    @SerialName("season_episodes") val seasonEpisodes: Int? = null,
)

internal fun WantedEntryDto.toWantedItem(apiUrl: String): WantedItem? {
    val kind = WantedKind.entries.firstOrNull { it.wire == kind } ?: return null
    val subtitle = when (kind) {
        WantedKind.Movie -> year?.toString().orEmpty()
        WantedKind.Book -> listOfNotNull(author, series).joinToString(" · ")
        WantedKind.TvSeason -> seasonLine()
    }
    return WantedItem(
        kind = kind,
        id = id,
        title = title,
        subtitle = subtitle,
        coverUrl = resolveUrlOrNull(apiUrl, artUrl).orEmpty(),
        wantStatus = wantStatus,
        hasFile = hasFile,
        showId = showId,
    )
}

private fun WantedEntryDto.seasonLine(): String {
    val name = if (isSpecial == true) "Specials" else "Season $seasonIdentifier"
    val wanted = episodes ?: 0
    val all = seasonEpisodes ?: wanted
    val count = if (wanted < all) "$wanted of $all episodes" else if (wanted == 1) "1 episode" else "$wanted episodes"
    return "$name · $count"
}
