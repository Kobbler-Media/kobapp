package dev.kobbler.app.data

/** Recently added with everything that opens the same page as one card, so a season landing is not a row of itself. */
internal fun List<RecentlyAddedItem>.groupedDrops(): List<RecentlyAddedItem> =
    groupBy { it.link ?: it.id }.values.map { drop ->
        val first = drop.first()
        if (drop.size == 1) return@map first
        val what = if (first.itemType == "episode") "episodes" else "items"
        first.copy(subtitle = "${drop.size} new $what", watched = drop.all { it.watched })
    }
