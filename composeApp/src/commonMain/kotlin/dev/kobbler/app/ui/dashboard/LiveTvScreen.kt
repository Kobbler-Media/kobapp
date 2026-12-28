package dev.kobbler.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.LiveFacets
import dev.kobbler.app.data.LiveFollowAiring
import dev.kobbler.app.data.LiveLeases
import dev.kobbler.app.data.LiveOnNow
import dev.kobbler.app.data.LiveTuner
import dev.kobbler.app.data.UserSettings
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.PinnedHeader
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.components.AsyncContent
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.ListSkeleton
import dev.kobbler.app.ui.components.SegmentedFilter
import dev.kobbler.app.ui.components.pageGutter
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.dashboard.livetv.FollowsDialog
import dev.kobbler.app.ui.dashboard.livetv.GuideChips
import dev.kobbler.app.ui.dashboard.livetv.GuideClock
import dev.kobbler.app.ui.dashboard.livetv.GuideFeed
import dev.kobbler.app.ui.dashboard.livetv.GuideModel
import dev.kobbler.app.ui.dashboard.livetv.GuidePhone
import dev.kobbler.app.ui.dashboard.livetv.GuideRecordings
import dev.kobbler.app.ui.dashboard.livetv.GuideStaleAfter
import dev.kobbler.app.ui.dashboard.livetv.GuideWide
import dev.kobbler.app.ui.dashboard.livetv.LastLiveChannelKey
import dev.kobbler.app.ui.dashboard.livetv.LiveChannelsTab
import dev.kobbler.app.ui.dashboard.livetv.ProgrammePanel
import dev.kobbler.app.ui.dashboard.livetv.TunerMeter
import dev.kobbler.app.ui.dashboard.livetv.TunerNotice
import dev.kobbler.app.ui.dashboard.livetv.entryRow
import dev.kobbler.app.ui.dashboard.livetv.guideRowKey
import dev.kobbler.app.ui.dashboard.livetv.learnedFavs
import dev.kobbler.app.ui.dashboard.livetv.nowInstant
import dev.kobbler.app.ui.dashboard.livetv.pickFavs
import dev.kobbler.app.ui.dashboard.livetv.refreshFollowAirings
import dev.kobbler.app.ui.dashboard.livetv.rememberFollowAirings
import dev.kobbler.app.ui.dashboard.livetv.rememberFollows
import dev.kobbler.app.ui.dashboard.livetv.rememberGuideClock
import dev.kobbler.app.ui.dashboard.livetv.toFav
import dev.kobbler.app.ui.imePaddingUnlessTv
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.kobfocus.LocalFocusScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// A 1080p TV is 540dp tall; below this the header drops to its compact title.
private val DenseLiveTvMaxHeight = 620.dp
// Narrower than this, a time-aligned grid shows less than two hours beside its channels.
private val GridMinWidth = 700.dp
private const val OnNowKey = "livetv-on-now"

internal enum class LiveTvTab(val label: String) {
    Guide("Guide"), Channels("Channels"), Recordings("Recordings"),
}

internal const val LiveTvTabKey = "livetv.tab"

private val LiveTvTabLabels = LiveTvTab.entries.map { it.label }

private data class LiveTvHeader(
    val tuners: List<LiveTuner>,
    val facets: LiveFacets,
    val totalChannels: Int,
    val leases: LiveLeases?,
)

@Composable
fun LiveTvScreen(
    api: KobblerApi,
    modifier: Modifier = Modifier,
    formFactor: FormFactor = FormFactor.Desktop,
    isActive: Boolean = true,
    gps: GlobalPlayerState? = null,
    onChannelClick: (String) -> Unit = {},
    onWatch: (LiveChannel) -> Unit = {},
    onRecordingClick: (String) -> Unit = {},
    onSeriesRulesClick: () -> Unit = {},
    onSeriesRule: ((guideId: String) -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
) {
    val focusScope = LocalFocusScope.current
    var tab by remember {
        mutableStateOf(LiveTvTab.entries.firstOrNull { it.name == UserSettings.getString(LiveTvTabKey) } ?: LiveTvTab.Guide)
    }
    val (headerState, headerRetry) = rememberCached("livetv-header") {
        coroutineScope {
            val tuners = async { api.getLiveTuners() }
            val leases = async { runCatching { api.getLiveLeases() }.getOrNull() }
            val page = api.getLiveChannels(limit = 1)
            LiveTvHeader(tuners = tuners.await(), facets = page.facets, totalChannels = page.total, leases = leases.await())
        }
    }
    val (onNowState, onNowRetry) = rememberCached(OnNowKey) { api.getLiveOnNow() }
    val onNow = (onNowState as? Async.Ready)?.value

    AsyncContent(headerState, skeleton = { ListSkeleton() }, onRetry = headerRetry, modifier = modifier) { header ->
        val clock = rememberGuideClock(active = isActive && tab == LiveTvTab.Guide)
        val model = rememberGuideModel(api, clock, onNow, onWatch, onChannelClick, onSeriesRule, onRecorded = headerRetry)

        // Coming back to the tab is coming back to what is on, and the one moment worth
        // reading the tuner again.
        var wasActive by remember { mutableStateOf(isActive) }
        LaunchedEffect(isActive) {
            if (isActive && !wasActive) {
                headerRetry()
                onNowRetry()
                refreshFollowAirings()
                model.feed.restart(nowInstant())
            }
            wasActive = isActive
        }

        val listState = rememberLazyListState()
        var lastChannelId by remember { mutableStateOf(UserSettings.getString(LastLiveChannelKey)) }
        var channelsEntry by remember { mutableStateOf<String?>(null) }
        val guideEntry = entryRow(model.rows, lastChannelId)?.channel?.id
        val entryKey = when (tab) {
            LiveTvTab.Guide -> guideEntry?.let(::guideRowKey)
            LiveTvTab.Channels -> channelsEntry
            LiveTvTab.Recordings -> null
        }
        var wantEntryFocus by remember { mutableStateOf(false) }
        LaunchedEffect(tab) { wantEntryFocus = true }
        LaunchedEffect(entryKey, wantEntryFocus) {
            if (entryKey == null) return@LaunchedEffect
            if (!wantEntryFocus && focusScope.save() != null) return@LaunchedEffect
            // The rows are lazy and register when they are measured, a frame after the list
            // they belong to is composed; asked any sooner, entry falls through to the tabs.
            withFrameNanos { }
            if (!focusScope.restore(entryKey)) focusScope.focusFirst()
            // After the call: clearing it first re-keys this effect and cancels it.
            wantEntryFocus = false
        }

        // The player covers this tab rather than replacing it, and channel switches inside
        // it only reach the setting, so closing it is the moment to catch up with them.
        val playerUp = gps?.isFullscreen == true
        LaunchedEffect(playerUp) {
            if (playerUp) return@LaunchedEffect
            val last = UserSettings.getString(LastLiveChannelKey)
            if (last == lastChannelId) return@LaunchedEffect
            lastChannelId = last
            wantEntryFocus = true
        }

        model.panel?.let { ProgrammePanel(it, model) }
        if (model.managingFollows) FollowsDialog(model.follows) { model.managingFollows = false }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = formFactor == FormFactor.Phone || (formFactor == FormFactor.Desktop && maxWidth < GridMinWidth)
            val dense = maxHeight < DenseLiveTvMaxHeight
            val dimens = KobappTheme.dimens
            val accent = KobappTheme.colors.accLive
            val gutter = pageGutter()
            val pageHeader: @Composable () -> Unit = {
                LiveTvTabs(header, tab, accent, compact, dense, gutter, onSearchClick) {
                    tab = it
                    UserSettings.putString(LiveTvTabKey, it.name)
                }
            }
            if (tab == LiveTvTab.Guide) {
                val notice = tunerNotice(api, onNow, compact, accent, onNowRetry)
                if (compact) {
                    GuidePhone(
                        model = model,
                        listState = listState,
                        entryChannel = guideEntry,
                        gutter = gutter,
                        notice = notice,
                        header = pageHeader,
                        chips = { GuideChips(model, header.facets, accent, PaddingValues(horizontal = gutter), onJump = null, onPickTime = {}) },
                    )
                } else {
                    GuideWide(
                        model = model,
                        listState = listState,
                        entryChannel = guideEntry,
                        gutter = gutter,
                        notice = notice,
                        header = pageHeader,
                        chips = { onJump, onPickTime ->
                            GuideChips(
                                model, header.facets, accent, PaddingValues(horizontal = gutter), onJump, onPickTime,
                                Modifier.padding(top = 2.dp, bottom = 8.dp),
                            )
                        },
                    )
                }
                return@BoxWithConstraints
            }
            PinnedHeader(header = pageHeader, modifier = Modifier.fillMaxSize().imePaddingUnlessTv()) {
                if (tab == LiveTvTab.Channels) {
                    LiveChannelsTab(
                        api = api,
                        facets = header.facets,
                        totalChannels = header.totalChannels,
                        accent = accent,
                        gutter = gutter,
                        lastChannelId = lastChannelId,
                        onEntry = { channelsEntry = it },
                        onChannelClick = { onChannelClick(it.id) },
                        onWatch = onWatch,
                        onFavouritesChanged = headerRetry,
                    )
                } else {
                    LiveRecordingsScreen(
                        api = api,
                        formFactor = formFactor,
                        showHeader = false,
                        onRecordingClick = onRecordingClick,
                        onSeriesRulesClick = onSeriesRulesClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberGuideModel(
    api: KobblerApi,
    clock: GuideClock,
    onNow: LiveOnNow?,
    onWatch: (LiveChannel) -> Unit,
    onOpenChannel: (String) -> Unit,
    onSeriesRule: ((String) -> Unit)?,
    onRecorded: () -> Unit,
): GuideModel {
    val scope = rememberCoroutineScope()
    val follows = rememberFollows(api)
    val airings by rememberUpdatedState(rememberFollowAirings(api).orEmpty().filter { it.source == LiveFollowAiring.Tuner }.mapNotNull { it.toFav() })
    val learned by rememberUpdatedState(remember(onNow) { learnedFavs(onNow) })
    val watch by rememberUpdatedState(onWatch)
    val open by rememberUpdatedState(onOpenChannel)
    val rule by rememberUpdatedState(onSeriesRule)
    val recorded by rememberUpdatedState(onRecorded)
    val model = remember(api) {
        GuideModel(
            feed = GuideFeed(clock.now) { from, to -> api.getLiveGuide(from = from.toString(), to = to.toString()) },
            clock = clock,
            follows = follows,
            recordings = GuideRecordings(api, scope) { recorded() },
            favs = { pickFavs(airings, learned, clock.now) },
            details = api::getLiveGuideEntry,
            onWatch = { watch(it) },
            onOpenChannel = { open(it) },
            onSeriesRule = if (onSeriesRule != null) ({ rule?.invoke(it) }) else null,
        )
    }
    LaunchedEffect(model) {
        snapshotFlow { clock.now }.collect { now ->
            if (now - model.feed.origin > GuideStaleAfter) model.feed.restart(now)
            if (airings.any { it.show.end <= now }) refreshFollowAirings()
        }
    }
    return model
}

@Composable
private fun LiveTvTabs(
    header: LiveTvHeader,
    selected: LiveTvTab,
    accent: Color,
    compact: Boolean,
    dense: Boolean,
    gutter: Dp,
    onSearch: (() -> Unit)?,
    onSelected: (LiveTvTab) -> Unit,
) {
    val dimens = KobappTheme.dimens
    val tuner = header.tuners.firstOrNull()
    val slots = header.leases?.total ?: tuner?.tunerCount ?: 0
    val inUse = header.leases?.inUse ?: tuner?.leasesInUse ?: 0
    // Only when it is the answer to "why can I not watch this". A count of free tuners
    // is a fact about the box, not about what is on tonight.
    val meter: @Composable () -> Unit = { if (slots > 0 && inUse >= slots) TunerMeter(inUse, slots, accent) }
    val tabs: @Composable (Modifier) -> Unit = { modifier ->
        SegmentedFilter(
            options = LiveTvTabLabels,
            selectedIndex = selected.ordinal,
            accent = accent,
            fillWidth = compact,
            modifier = modifier,
            onSelected = { onSelected(LiveTvTab.entries[it]) },
        )
    }
    // Above the content: a focus ring is drawn outside the control it belongs to, and the
    // list is the next sibling — it painted over the top half of the ring.
    Box(Modifier.zIndex(1f).padding(horizontal = gutter).padding(top = if (dense || compact) dimens.s2 else dimens.s4)) {
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.s2)) {
                tabs(Modifier.weight(1f))
                meter()
            }
        } else {
            BrowseHeader(
                title = "Live TV",
                accent = accent,
                compact = dense,
                onSearch = onSearch,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.s3)) {
                        meter()
                        tabs(Modifier)
                    }
                },
            )
        }
    }
}

/** A recording about to miss its tuner, and the later airing that would do instead. */
@Composable
private fun tunerNotice(api: KobblerApi, onNow: LiveOnNow?, compact: Boolean, accent: Color, onRecorded: () -> Unit): (@Composable () -> Unit)? {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusScope.current
    val notice = onNow?.tunerNotice
    var dismissed by remember(notice?.guide?.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    if (notice == null || dismissed) return null
    return {
        TunerNotice(
            notice = notice,
            busy = busy,
            accent = accent,
            compact = compact,
            onIgnore = {
                dismissed = true
                scope.launch { focus.focusFirst() }
            },
            onRecordAlternative = { guideId ->
                scope.launch {
                    busy = true
                    runCatching { api.recordLiveGuideEntry(guideId) }.onSuccess {
                        dismissed = true
                        onRecorded()
                        launch { focus.focusFirst() }
                    }
                    busy = false
                }
            },
        )
    }
}
