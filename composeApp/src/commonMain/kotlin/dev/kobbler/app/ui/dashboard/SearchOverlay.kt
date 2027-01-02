package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.kobbler.app.data.DiscoverItem
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.SearchResult
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleKind
import dev.kobbler.app.data.TitleNarrow
import dev.kobbler.app.data.UserSettings
import dev.kobbler.app.data.WallItem
import dev.kobbler.app.platform.BackHandler
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.KeyboardCompletions
import dev.kobbler.app.platform.rememberVoiceInputLauncher
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.FocusEdgeSlack
import dev.kobbler.app.ui.components.SectionHeading
import dev.kobbler.app.ui.imePaddingUnlessTv
import dev.kobbler.app.ui.kobKeyboardShown
import dev.kobbler.app.ui.safeTopPadding
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.LocalFocusScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val RECENT_MAX = 8
private const val RECENT_KEY = "search_recents"
internal const val SearchResultsTag = "search-results"

/** The TV keys' column; the wall has the rest. */
private val KeysWidth = 252.dp
private const val TvSuggestions = 4

/** Three across the narrowest phone. */
private val PhonePosterWidth = 96.dp

@Composable
fun SearchOverlay(
    api: KobblerApi,
    scope: SearchScope,
    onScopeChange: (SearchScope) -> Unit,
    query: TextFieldState,
    onDismiss: () -> Unit,
    onResultClick: (SearchResult) -> Unit,
    onDiscoverItemClick: (DiscoverItem) -> Unit = {},
    /** Opens a whole list of films and shows. Null where those lists are closed, as they are to kids. */
    onBrowse: ((TitleFilter) -> Unit)? = null,
    formFactor: FormFactor = FormFactor.Desktop,
    keyboardShown: Boolean = kobKeyboardShown,
    /**
     * Whether search should take focus. False while the search page is on screen but the
     * viewer is still in the sidebar: focus there would eat the D-pad keys the rail needs.
     */
    autoFocusQuery: Boolean = true,
    scopes: List<SearchScope> = SearchScope.entries,
    session: SearchSession = remember { SearchSession() },
) {
    val colors = KobappTheme.colors
    val tv = formFactor == FormFactor.TV
    val phone = formFactor == FormFactor.Phone
    val narrowKind = if (onBrowse == null) null else scope.narrows(scopes)
    val narrow = if (narrowKind == null) TitleNarrow() else session.narrow
    val text = query.text.toString()
    val blank = text.isBlank()
    val searchKey = SearchKey(text, narrow)
    val returning = remember { session.takeReturn(searchKey.takeUnless { blank }) }
    val gridState = rememberLazyGridState(returning?.index ?: 0, returning?.offset ?: 0)
    val field = remember { FocusRequester() }
    val strip = remember { FocusRequester() }
    var recents by remember { mutableStateOf(loadRecents()) }
    // Committing a query, by picking one or pressing the keyboard's go, hands focus to the first
    // result once there is one; typing does not, or every letter would yank it out of the field.
    var focusResults by remember { mutableStateOf(false) }

    LoadSearch(session, api, searchKey, scope, scopes)
    LoadPopular(session, api, narrow, enabled = blank && onBrowse != null)

    val answered = session.wallKey == searchKey
    // Held back until the wall they go under is there.
    val late = if (answered) session.late.toList() else emptyList()
    val walls = remember(session.wall, late, scopes) { scopes.associateWith { searchWall(session.wall.orEmpty(), late, it) } }
    val wall = walls[scope] ?: searchWall(session.wall.orEmpty(), late, scope)
    val popular = remember(session.popular, scope) { session.popular.filter { scope.includes(WallItem.Known(it)) } }

    val shownNow = Triple(session.wallKey, scope, blank)
    var shownLast by remember { mutableStateOf(shownNow) }
    LaunchedEffect(shownNow) {
        if (shownNow != shownLast) gridState.requestScrollToItem(0)
        shownLast = shownNow
    }

    val keepTerm = {
        val term = text.trim()
        if (term.isNotEmpty()) {
            recents = (listOf(term) + recents.filter { !it.equals(term, ignoreCase = true) }).take(RECENT_MAX)
            UserSettings.putString(RECENT_KEY, recents.joinToString("\n"))
        }
    }
    val pick: (String) -> Unit = {
        query.setTextAndPlaceCursorAtEnd(it)
        focusResults = !phone
    }
    val submit = {
        keepTerm()
        focusResults = !phone
    }

    val escape = Modifier.onPreviewKeyEvent { event ->
        (event.type == KeyEventType.KeyDown && event.key == Key.Escape).also { if (it) onDismiss() }
    }
    BackHandler { onDismiss() }

    // Its own scope, so the keyed cards below register here and not in the detached
    // global one shared with the screen underneath. Entry focus is set explicitly.
    FocusScopeHost(id = "search-overlay", restoreEnabled = false) {
        val focusScope = LocalFocusScope.current
        val leaving: (() -> Unit) -> Unit = { open ->
            session.leaveFor(focusScope.focused, gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
            keepTerm()
            open()
            onDismiss()
        }
        val opens = SearchOpens(
            hit = { leaving { onResultClick(it.toSearchResult(api.apiUrl)) } },
            title = { leaving { onDiscoverItemClick(it) } },
            live = { leaving { onResultClick(SearchResult(type = LiveChannelResultType, id = it.id, title = it.name)) } },
            iptv = { leaving { onResultClick(SearchResult(type = IptvChannelResultType, id = it.id, title = it.name)) } },
            scope = onScopeChange,
        )
        val browse: (TitleFilter) -> Unit = { leaving { onBrowse?.invoke(it) } }

        EntryFocus(autoFocusQuery, returning?.let { listOfNotNull(it.focusKey, wall.firstKey) }, touch = phone) {
            if (tv) focusScope.restore(FirstSearchKey, maxFrames = 40) else field.requestFocus()
        }
        FocusFirstResult(focusResults, wall.firstKey.takeIf { answered }) { focusResults = false }

        val wantScope = rememberCoroutineScope()
        val suggestions = session.suggestions.filterNot { it.title.equals(text.trim(), ignoreCase = true) }
        val loading = !blank && (!answered || searchSources(scope, scopes, narrow.narrows).any(session::owes))

        // By distance alone, the keys pass over the strip between a field this wide and the chips.
        val stripShown = formFactor == FormFactor.Desktop && suggestions.isNotEmpty()
        val lateTitles = wall.late.filterIsInstance<LateResults.Titles>().flatMap { it.items }
        val toLate: () -> Unit = {
            wantScope.launch {
                gridState.scrollToItem(wall.firstLateItem(scope))
                if (!phone) lateTitles.firstOrNull()?.let { focusScope.restore(it.focusKey, maxFrames = 40) }
            }
        }
        val filters: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (scopes.size > 1) {
                    SearchScopeChips(scope, scopes, count = { option -> walls[option]?.size.takeUnless { blank } }, onSelect = onScopeChange, above = if (stripShown) strip else FocusRequester.Default)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (narrowKind != null) SearchFilters(session, api, text, narrowKind, onBrowse = browse)
                    }
                    if (!blank) SearchLateLine(loading, lateTitles.size, failed = answered && session.failures.isNotEmpty(), onJump = toLate, Modifier.padding(start = 12.dp))
                }
            }
        }
        val results: @Composable (Modifier, PaddingValues) -> Unit = { modifier, padding ->
            FocusEdgeSlack {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (phone) PhonePosterWidth else KobappTheme.dimens.posterWidth),
                    state = gridState,
                    modifier = modifier.testTag(SearchResultsTag),
                    horizontalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s3),
                    verticalArrangement = Arrangement.spacedBy(KobappTheme.dimens.s3),
                    contentPadding = padding,
                ) {
                    when {
                        blank -> beforeTyping(
                            recents = recents,
                            onPick = pick,
                            onForget = {
                                recents = emptyList()
                                UserSettings.remove(RECENT_KEY)
                            },
                            onBrowseMatches = narrowKind?.takeIf { narrow.narrows }?.let { kind -> { browse(narrow.toFilter(kind)) } },
                            popular = popular,
                        ) { item -> WallPoster(WallItem.Known(item), api, wantScope, opens) }
                        else -> {
                            searchWallItems(wall, scope, api, wantScope, opens)
                            val failures = if (answered) session.failures.entries.sortedBy { it.key } else emptyList()
                            items(failures, key = { "failed.${it.key}" }, span = { GridItemSpan(maxLineSpan) }) { (source, message) ->
                                SearchFailureLine(source, message)
                            }
                            when {
                                loading && answered && wall.isEmpty -> fullWidthItem("still-looking") { SearchNote("Nothing yet for “${text.trim()}”. Still checking other sources…") }
                                loading -> Unit
                                wall.isEmpty && failures.isEmpty() -> fullWidthItem("no-results") { SearchNote("Nothing found for “${text.trim()}”") }
                            }
                        }
                    }
                }
            }
        }

        if (tv) {
            TvSearch(query, scope, field, onTyped = { focusResults = false }, onSubmit = submit, suggestions.map { it.title }, pick, escape, filters, results)
        } else {
            val gutter = if (phone) KobappTheme.dimens.pageGutterPhone else KobappTheme.dimens.pageGutter
            val inset = Modifier.fillMaxWidth().padding(horizontal = gutter)
            Column(Modifier.fillMaxSize().background(colors.bg).safeTopPadding().imePaddingUnlessTv().then(escape)) {
                Box(inset) {
                    val below = Modifier.focusProperties { if (stripShown) down = strip }
                    SearchBar(query, scope.placeholder, { focusResults = false }, submit, onDismiss, phone, below.focusRequester(field))
                }
                // Keeps its height while it is between answers, so the wall under it stays put.
                if (!phone) Box(inset.height(52.dp)) {
                    if (stripShown) SearchSuggestionStrip(suggestions, pick, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), strip)
                }
                filters(inset.padding(bottom = 8.dp))
                results(
                    Modifier.fillMaxWidth().weight(1f),
                    PaddingValues(start = gutter, end = gutter, top = 8.dp, bottom = 32.dp),
                )
                if (phone && keyboardShown && suggestions.isNotEmpty()) {
                    SearchSuggestionStrip(suggestions, pick, Modifier.fillMaxWidth().border(1.dp, colors.lineSoft).navigationBarsPadding())
                }
            }
        }
    }
}

@Composable
private fun TvSearch(
    query: TextFieldState,
    scope: SearchScope,
    field: FocusRequester,
    onTyped: () -> Unit,
    onSubmit: () -> Unit,
    suggestions: List<String>,
    onPick: (String) -> Unit,
    escape: Modifier,
    filters: @Composable (Modifier) -> Unit,
    results: @Composable (Modifier, PaddingValues) -> Unit,
) {
    // The field takes focus only to be typed in with the TV's own keyboard, which opens on focus.
    var systemKeyboard by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    LaunchedEffect(systemKeyboard) { if (systemKeyboard) field.requestFocus() }
    val voice = rememberVoiceInputLauncher { spoken ->
        query.setTextAndPlaceCursorAtEnd(spoken)
        onSubmit()
    }
    Row(
        Modifier
            .fillMaxSize()
            .background(KobappTheme.colors.bg)
            .then(escape)
            .onPreviewKeyEvent { event -> !fieldFocused && query.typeFrom(event).also { if (it) onTyped() } },
    ) {
        Column(
            Modifier.width(KeysWidth + 28.dp).fillMaxHeight().padding(start = 20.dp, end = 8.dp, top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KeyboardCompletions(suggestions, onPick) {
                SearchField(
                    query, scope.placeholder, onTyped, onSubmit, Modifier.fillMaxWidth(),
                    Modifier
                        .focusRequester(field)
                        .onFocusChanged {
                            if (fieldFocused && !it.isFocused) systemKeyboard = false
                            fieldFocused = it.isFocused
                        },
                    enabled = systemKeyboard,
                )
            }
            SearchKeyboard(query, onSystemKeyboard = { systemKeyboard = true }, onVoice = voice?.takeIf { it.isAvailable }?.let { it::start })
            SearchSuggestionColumn(suggestions.take(TvSuggestions), onPick)
        }
        // A group, so Up from a card on the left looks to the filters before the keys beside them.
        Column(Modifier.weight(1f).fillMaxHeight().focusGroup()) {
            filters(Modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp, top = 24.dp, bottom = 4.dp))
            results(Modifier.fillMaxWidth().weight(1f), PaddingValues(start = 12.dp, end = 32.dp, top = 12.dp, bottom = 40.dp))
        }
    }
}

private fun LazyGridScope.beforeTyping(
    recents: List<String>,
    onPick: (String) -> Unit,
    onForget: () -> Unit,
    onBrowseMatches: (() -> Unit)?,
    popular: List<DiscoverItem>,
    poster: @Composable (DiscoverItem) -> Unit,
) {
    if (onBrowseMatches != null) fullWidthItem("browse-matches") {
        FilterChipRow { FilterChip("browse-matches", "Browse everything that matches", false, onBrowseMatches) }
    }
    if (recents.isNotEmpty()) fullWidthItem("recents") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading("Recent searches")
            FilterChipRow {
                recents.forEach { term -> FilterChip("recent.$term", term, false) { onPick(term) } }
                FilterChip("clear-recents", "Clear recent", false, onForget)
            }
        }
    }
    when {
        popular.isNotEmpty() -> {
            fullWidthItem("popular") { SectionHeading(if (onBrowseMatches != null) "Popular matches" else "Popular now") }
            items(popular, key = { it.focusKey }) { poster(it) }
        }
        recents.isEmpty() -> fullWidthItem("empty-hint") { SearchNote("Start typing to search your library and beyond") }
    }
}

@Composable
private fun SearchNote(text: String) = Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
    Text(text, style = KobappTheme.type.body, color = KobappTheme.colors.textLo)
}

@Composable
private fun LoadPopular(session: SearchSession, api: KobblerApi, narrow: TitleNarrow, enabled: Boolean) {
    LaunchedEffect(narrow, enabled) {
        if (!enabled || session.popularKey == narrow) return@LaunchedEffect
        try {
            session.popular = api.getDiscoverList(narrow.toFilter(TitleKind.All)).items
            session.popularKey = narrow
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            session.popular = emptyList()
        }
    }
}

/**
 * Back from a result the viewer opened, focus goes back to that card; [start] instead would
 * raise the on-screen keyboard over the results they came back to.
 */
@Composable
private fun EntryFocus(enabled: Boolean, returnTo: List<String>?, touch: Boolean, start: suspend () -> Unit) {
    val scope = LocalFocusScope.current
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        if (returnTo?.any { scope.restore(it, maxFrames = 40) } == true) return@LaunchedEffect
        // A card under a finger never takes focus.
        if (returnTo == null || !touch) start()
    }
}

/**
 * Waits for [key] to exist and focuses it. The wall is still being composed when a query
 * commits, so this cannot be a single requestFocus: [dev.kobbler.kobfocus.FocusScope.restore]
 * retries across frames until the card it names is there.
 */
@Composable
private fun FocusFirstResult(armed: Boolean, key: String?, onDone: () -> Unit) {
    val scope = LocalFocusScope.current
    LaunchedEffect(armed, key) {
        if (!armed || key == null) return@LaunchedEffect
        if (scope.restore(key, maxFrames = 40)) onDone()
    }
}

private fun loadRecents(): List<String> =
    UserSettings.getString(RECENT_KEY)?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
