package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.kobbler.app.ui.components.KobChip
import dev.kobbler.app.ui.components.KobChipStyle
import dev.kobbler.kobfocus.focusKey
import dev.kobbler.kobfocus.focusKeyGroup

internal fun searchScopeTag(scope: SearchScope) = "search-scope-${scope.name}"

/** What to keep of the wall: everything found is already here, so a press only hides or shows. */
@Composable
internal fun SearchScopeChips(
    scope: SearchScope,
    scopes: List<SearchScope>,
    count: (SearchScope) -> Int?,
    onSelect: (SearchScope) -> Unit,
    modifier: Modifier = Modifier,
    above: FocusRequester = FocusRequester.Default,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.focusKeyGroup("scopes").horizontalScroll(rememberScrollState()),
    ) {
        scopes.forEach { option ->
            val view = remember { BringIntoViewRequester() }
            LaunchedEffect(option == scope) { if (option == scope) view.bringIntoView() }
            KobChip(
                text = listOfNotNull(option.label, count(option)?.takeIf { it > 0 }).joinToString("  "),
                style = if (option == scope) KobChipStyle.FilterChosen else KobChipStyle.Filter,
                onClick = { onSelect(option) },
                modifier = Modifier
                    .focusProperties { up = above }
                    .focusKey(option.name, entryEligible = false)
                    .bringIntoViewRequester(view)
                    .testTag(searchScopeTag(option)),
            )
        }
    }
}
