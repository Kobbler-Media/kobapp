package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.WantedAction
import dev.kobbler.app.data.WantedBulkResponse
import dev.kobbler.app.data.WantedItem

internal data class WantedBulkReport(val message: String, val failed: Boolean)

private fun plural(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"

internal fun wantedBulkReport(action: WantedAction, response: WantedBulkResponse, items: List<WantedItem>): WantedBulkReport {
    val titles = items.associate { it.key to it.title }
    val failures = response.results.filter { it.outcome == "failed" }.map { r ->
        val title = titles["${r.kind}:${r.id}"] ?: r.id
        if (r.error.isNullOrBlank()) title else "$title (${r.error})"
    }
    val skipped = response.skipped
    val parts = buildList {
        if (response.done > 0) {
            add(
                when (action) {
                    WantedAction.Search -> "Searching for ${plural(response.done, "item")}."
                    WantedAction.Unwant -> "Stopped looking for ${plural(response.done, "item")}."
                    WantedAction.Cancel -> "Cancelled ${plural(response.done, "download")}."
                },
            )
        }
        if (skipped > 0) {
            add(
                when (action) {
                    WantedAction.Cancel -> "$skipped had nothing downloading."
                    else -> if (skipped == 1) "1 was already gone." else "$skipped were already gone."
                },
            )
        }
        if (failures.isNotEmpty()) add("Failed: ${failures.joinToString(", ")}.")
    }
    return WantedBulkReport(parts.joinToString(" "), failed = failures.isNotEmpty())
}
