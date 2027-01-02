package dev.kobbler.app.ui.dashboard

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo

internal const val WallPath = "/api/v1/admin/search/wall"

/** The server's answer holding the library's [hits] and then the titles [known] from elsewhere, each as JSON. */
internal fun wallOf(vararg hits: String, known: List<String> = emptyList()): String =
    (hits.map { """{"from":"library","hit":$it}""" } + known.map { """{"from":"catalogue","item":$it}""" }).joinToString(",", """{"items":[""", "]}")

internal fun knownTitle(id: String, title: String, type: String = "movie", poster: String? = null): String =
    """{"provider":"tmdb","provider_id":"$id","media_type":"$type","title":"$title","year":2020${poster?.let { ""","poster_url":"$it"""" }.orEmpty()}}"""

@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.scopeChip(scope: SearchScope): SemanticsNodeInteraction = onNodeWithTag(searchScopeTag(scope))

@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.scopeLabels(): List<String> = SearchScope.entries.flatMap { scope ->
    onAllNodesWithTag(searchScopeTag(scope)).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }
}

@OptIn(ExperimentalTestApi::class)
internal fun DesktopComposeUiTest.pickScope(scope: SearchScope) {
    scopeChip(scope).performScrollTo().performClick()
    waitForIdle()
}
