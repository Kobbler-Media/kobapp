package dev.kobbler.app.ui.navigation

import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.ui.components.BackButtonSize
import dev.kobbler.app.ui.components.Lucide
import dev.kobbler.app.offline.Offline
import dev.kobbler.app.ui.components.ComicSkeleton
import dev.kobbler.app.ui.components.ReaderSkeleton
import dev.kobbler.app.ui.components.PlayerSkeleton
import dev.kobbler.app.ui.components.ChannelSkeleton
import dev.kobbler.app.ui.components.trackConfirmRelease
import dev.kobbler.app.ui.dashboard.WantedTab
import dev.kobbler.app.ui.detail.refreshesForProgress
import dev.kobbler.app.ui.components.Async
import dev.kobbler.app.ui.detail.DetailSkeleton
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.kobbler.app.platform.BackHandler
import dev.kobbler.app.data.*
import dev.kobbler.app.data.CastMember
import dev.kobbler.app.data.FilmographyCredit
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.ui.detail.LocalPageWheel
import dev.kobbler.app.ui.detail.LocalTitleLinks
import dev.kobbler.app.ui.detail.PageWheel
import dev.kobbler.app.ui.detail.TitleLinks
import dev.kobbler.app.ui.detail.wheelTurns
import dev.kobbler.app.theme.KobappColorsDefault
import dev.kobbler.app.theme.KobappDimensDefault
import dev.kobbler.kobfocus.FocusScopeHost
import dev.kobbler.kobfocus.arrowsMoveFocus
import dev.kobbler.kobfocus.focusInert
import dev.kobbler.kobfocus.LocalFocusScopeStore
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.LocalKobappDimens
import dev.kobbler.app.theme.LocalSection
import dev.kobbler.app.ui.kobChromeInsets
import dev.kobbler.app.ui.UnderTopBar
import dev.kobbler.app.theme.Section
import dev.kobbler.app.ui.components.LocalTvFocusDecor
import dev.kobbler.app.ui.components.LocalCoveredByPlayer
import dev.kobbler.app.ui.components.DataCache
import dev.kobbler.app.ui.dashboard.home.forYouRefusals
import dev.kobbler.app.ui.dashboard.DiscoverBrowse
import dev.kobbler.app.ui.dashboard.DiscoverListBrowse
import dev.kobbler.app.ui.dashboard.DiscoverListScreen
import dev.kobbler.app.ui.dashboard.DiscoverScreen
import dev.kobbler.app.ui.components.hiddenWhenCovered
import dev.kobbler.app.ui.player.rememberPlayerCoversScreen
import dev.kobbler.app.ui.components.AsyncContent
import dev.kobbler.app.ui.components.RefreshOnEvents
import dev.kobbler.app.ui.components.rememberCached
import dev.kobbler.app.ui.dashboard.SearchScope
import dev.kobbler.app.ui.dashboard.SearchSession
import dev.kobbler.app.ui.dashboard.ActivityTab
import dev.kobbler.app.ui.dashboard.HomeScreen
import dev.kobbler.app.ui.dashboard.LibraryHubScreen
import dev.kobbler.app.ui.dashboard.MoreScreen
import dev.kobbler.app.ui.player.AudiobookPlayerScreen
import dev.kobbler.app.ui.player.GlobalPlayerState
import dev.kobbler.app.ui.player.PersistentVideoSurface
import dev.kobbler.app.ui.dashboard.BooksScreen
import dev.kobbler.app.ui.dashboard.MoviesScreen
import dev.kobbler.app.ui.dashboard.TvShowsScreen
import dev.kobbler.app.ui.dashboard.WatchlistScreen
import dev.kobbler.app.ui.detail.AuthorDetailScreen
import dev.kobbler.app.ui.detail.BookDetailScreen
import dev.kobbler.app.ui.detail.DiscoverDetailScreen
import dev.kobbler.app.ui.detail.SeriesDetailScreen
import dev.kobbler.app.ui.player.InlineEpisodePlayer
import dev.kobbler.app.ui.player.InlineMoviePlayer
import dev.kobbler.app.ui.player.InlineTvPlayer
import dev.kobbler.app.ui.reader.ComicReader
import dev.kobbler.app.ui.reader.ReaderScreen
import dev.kobbler.app.ui.player.PlaybackSessionHeartbeat
import dev.kobbler.app.ui.player.failureShowsInPlayer
import dev.kobbler.app.ui.player.back
import dev.kobbler.app.ui.player.watchPlayback
import dev.kobbler.app.ui.player.levelLoudness
import dev.kobbler.app.ui.player.playerEngineChoice

// -- Navigation destinations --

sealed interface Destination {
    sealed class Tab(val title: String, val icon: ImageVector, val accentColor: Color) : Destination {
        data object Home : Tab("Home", Lucide.House, KobappColorsDefault.accHome)
        data object Discover : Tab("Discover", Lucide.Compass, KobappColorsDefault.accHome)
        data object Movies : Tab("Movies", Lucide.Clapperboard, KobappColorsDefault.accMovies)
        data object TvShows : Tab("TV shows", Lucide.Tv, KobappColorsDefault.accTv)
        data object Sports : Tab("Sports", Lucide.Trophy, KobappColorsDefault.accSports)
        data object Books : Tab("Books", Lucide.BookOpen, KobappColorsDefault.accBooks)
        data object Audiobooks : Tab("Audiobooks", Lucide.Headphones, KobappColorsDefault.accAudio)
        data object LiveTv : Tab("Live TV", Lucide.Radio, KobappColorsDefault.accLive)
        data object Iptv : Tab("IPTV", Lucide.SatelliteDish, KobappColorsDefault.accIptv)
        data object Watchlist : Tab("Watchlist", Lucide.Bookmark, KobappColorsDefault.accHome)
        data object Downloads : Tab("Downloads", Lucide.Download, KobappColorsDefault.accMovies)
        data object Offline : Tab("Offline", Lucide.HardDriveDownload, KobappColorsDefault.ok)
        data object Calendar : Tab("Calendar", Lucide.Calendar, KobappColorsDefault.accCal)
        data object Settings : Tab("Settings", Lucide.Settings, KobappColorsDefault.accSet)
        data object Activity : Tab("Activity", Lucide.History, KobappColorsDefault.accNotif)

        /** The two pages behind a phone's bottom bar that lead to the rest. */
        data object Library : Tab("Library", Lucide.Library, KobappColorsDefault.accHome)
        data object More : Tab("More", Lucide.Ellipsis, KobappColorsDefault.accHome)
    }

    data object Profile : Destination
    data object WatchHistory : Destination
    data object Menu : Destination
    data object HomeRows : Destination
    data object DiscoverList : Destination

    data class MovieDetail(val movieId: String, val autoPlay: Boolean = false) : Destination
    data class TvShowDetail(
        val showId: String,
        val autoPlay: Boolean = false,
        val isEpisodeId: Boolean = false,
        val seasonId: String? = null,
    ) : Destination
    data class EpisodeDetail(val episodeId: String) : Destination
    data class BookDetail(val bookId: String) : Destination
    data class AuthorDetail(val authorId: String) : Destination
    data class SeriesDetail(val seriesId: String) : Destination
    data class AudiobookPlayer(val bookId: String, val fromStart: Boolean = false) : Destination
    data class BookReader(val bookId: String, val fromStart: Boolean = false) : Destination
    data class ComicViewer(val bookId: String) : Destination
    data class DiscoverItemDetail(val mediaType: String, val provider: String, val providerId: String) : Destination
    data class PersonDetail(val personId: String) : Destination
    data class DiscoverPerson(val tmdbId: String) : Destination
    data class IptvChannelDetail(val channelId: String) : Destination
    data class LiveChannelDetail(val channelId: String) : Destination
    data class LiveRecordingDetail(val recordingId: String) : Destination
    data class LiveSeriesRuleDetail(val ruleId: String?, val seedGuideId: String? = null) : Destination
}

// -- Navigation state --

class NavigationState {
    private val _stack = mutableStateListOf<Destination>(Destination.Tab.Home)
    val current: Destination get() = _stack.last()
    val depth: Int get() = _stack.size
    internal val openPages: List<String> get() = _stack.mapIndexed(::pageKey)
    internal val currentPage: String get() = openPages.last()

    private fun pageKey(at: Int, page: Destination) = "${at + 1}.$page"
    val currentTab: Destination.Tab get() = _stack.filterIsInstance<Destination.Tab>().lastOrNull() ?: Destination.Tab.Home

    // Search is a page but not a Destination, so the stack alone would land BACK from a
    // result on whatever tab was underneath. The depth of the page it opened is kept instead.
    var searchOpen by mutableStateOf(false)
    val searchQuery = TextFieldState()
    var searchScope by mutableStateOf(SearchScope.All)
    val searchSession = SearchSession()
    var discoverList = DiscoverListBrowse()
        private set
    val discoverPage = DiscoverBrowse()
    private var searchResultDepth = -1
    var unread by mutableIntStateOf(0)
    internal val activityTab = mutableStateOf(ActivityTab.History)
    internal val wantedTab = mutableStateOf(WantedTab.Downloads)
    internal var unreadCounts by mutableIntStateOf(0)
        private set

    /** The inbox was read somewhere other than its own page, which a change of tab would follow. */
    internal fun recountUnread() {
        unreadCounts++
    }

    fun openSearch(from: Destination.Tab = currentTab) {
        searchScope = SearchScope.forTab(from)
        searchQuery.clearText()
        searchSession.reset()
        searchOpen = true
    }

    fun openDiscoverList(filter: TitleFilter) {
        discoverList = DiscoverListBrowse(filter)
        navigate(Destination.DiscoverList)
    }

    fun openDiscoverListFromSearch(filter: TitleFilter) {
        discoverList = DiscoverListBrowse(filter)
        navigateFromSearch(Destination.DiscoverList)
    }

    fun navigate(dest: Destination) {
        if (dest is Destination.Tab) {
            if (dest == Destination.Tab.Activity) activityTab.value = if (unread > 0) ActivityTab.Notifications else ActivityTab.History
            _stack.clear()
            _stack.add(dest)
            searchResultDepth = -1
            searchSession.reset()
        } else {
            _stack.add(dest)
        }
    }

    /** Opens a tab over the page that leads to it, so BACK returns there. */
    internal fun openTab(tab: Destination.Tab) {
        _stack.add(tab)
    }

    internal fun openActivity(tab: ActivityTab) {
        openTab(Destination.Tab.Activity)
        activityTab.value = tab
    }

    /**
     * Swap [from] for [to] where it sits in the stack, so BACK never returns to a page that
     * would only send the viewer forward again. A [to] already directly beneath absorbs it.
     */
    fun replace(from: Destination, to: Destination) {
        val i = _stack.lastIndexOf(from)
        if (i < 0) return
        if (_stack.getOrNull(i - 1) == to) {
            _stack.removeAt(i)
            if (searchResultDepth > i) searchResultDepth--
        } else {
            _stack[i] = to
        }
    }

    fun navigateFromSearch(dest: Destination) {
        searchOpen = false
        navigate(dest)
        searchResultDepth = _stack.size
    }

    fun goBack(): Boolean {
        if (_stack.size <= 1) return false
        if (_stack.size == searchResultDepth) {
            searchResultDepth = -1
            searchOpen = true
        }
        _stack.removeAt(_stack.lastIndex)
        return true
    }

    /** Home stands in for a tab that has left the menu; a page opened from it stays open. */
    fun leaveMissingTab(config: NavConfig) {
        val tab = currentTab
        if (tab != Destination.Tab.Settings && tab !in config.menuTabs && tab !in config.bottomBarTabs) replace(tab, Destination.Tab.Home)
    }

    fun backFromRail(): Boolean {
        if (current == Destination.Tab.Home) return false
        navigate(Destination.Tab.Home)
        return true
    }
}

// -- Adaptive scaffold --

@Composable
fun AdaptiveScaffold(auth: AuthState, formFactor: FormFactor, onToggleFullscreen: (() -> Unit)? = null, isFullscreen: Boolean = false) {
    val nav = remember { NavigationState() }
    val canWant = auth.canWant
    val menu = auth.menu
    val isKids = auth.isKids
    val navConfig = remember(menu, canWant, isKids) { navConfigFor(menu, canWant, isKids = isKids) }
    LaunchedEffect(navConfig) { nav.leaveMissingTab(navConfig) }
    val isAdmin = auth.role == "admin"
    val api = remember(auth.apiUrl, auth.token, canWant, isAdmin) {
        val url = auth.apiUrl ?: return@remember null
        val tok = auth.token ?: return@remember null
        KobblerApi(auth.httpClient, url, tok, canWant = canWant, canManageKids = isAdmin, canDelete = isAdmin, isAdmin = isAdmin, offline = Offline.engine)
    }
    if (api != null) FollowMenu(auth, api)
    LaunchedEffect(api) {
        val engine = Offline.engine ?: return@LaunchedEffect
        engine.attach(api ?: return@LaunchedEffect, kids = auth.isKids)
        // Opened with no way to reach the server, the app starts where everything still works.
        if (nav.current == Destination.Tab.Home && engine.store.index.value.items.isNotEmpty() && !engine.reachability.check()) {
            nav.navigate(Destination.Tab.Offline)
        }
    }

    // Global player — one instance for the entire app
    val player = if (dev.kobbler.app.platform.supportsVideoPlayback) {
        dev.kobbler.kobplayer.rememberPlayerAsync(dev.kobbler.kobplayer.PlayerConfig(engine = playerEngineChoice.active))
    } else {
        null
    }
    val gps = remember { GlobalPlayerState() }
    val playing = gps.showsPlayerSurface
    LaunchedEffect(playing, playerEngineChoice.chosen) { playerEngineChoice.settle(playing) }
    val audio = dev.kobbler.app.ui.player.rememberSharedAudioPlayer()
    dev.kobbler.app.ui.player.AudioManners(player, audio, formFactor)
    val scope = rememberCoroutineScope()
    if (api != null) {
        dev.kobbler.app.ui.player.LiveSessionHeartbeat(gps, api, player)
        dev.kobbler.app.ui.player.ReleaseSessionsOnLeave(gps, api)
        if (player != null) dev.kobbler.app.ui.player.ReportLiveWatching(gps, api, player)
    }
    // A cast to this TV plays on its own player, as the sender: whatever the player does to
    // the server while a cast title is up has to go out with the sender's credential.
    val castReceiver = if (player != null && api != null) dev.kobbler.app.castreceiver.rememberCastReceiver(gps, player, api) else null
    val playerApi = castReceiver?.apiFor(gps.mediaId) ?: api
    // One sender for the app: a cast session outlives the screen that started it, and
    // picking one up again on launch is the same handover as starting it.
    val cast = remember { dev.kobbler.app.platform.castManager() }
    if (api != null) {
        dev.kobbler.app.ui.player.CastHandoff(cast, gps, api, player) { type, id ->
            when (type) {
                "movie" -> nav.navigate(Destination.MovieDetail(id, autoPlay = true))
                "episode" -> nav.navigate(Destination.TvShowDetail(id, autoPlay = true, isEpisodeId = true))
            }
        }
        dev.kobbler.app.ui.player.CastSystemTransport(cast, gps)
    }
    dev.kobbler.app.watchnext.HomeWatchNextSession(auth, api) { navigateContinueItem(nav, gps, it) }

    val isNonVideoPlayerScreen = nav.current is Destination.AudiobookPlayer || nav.current is Destination.BookReader || nav.current is Destination.ComicViewer

    // A stream that never starts and a libVLC failure both used to reach nothing, so an
    // unopenable one showed as a spinner that never resolved. One collector for the app.
    if (player != null && playerApi != null) {
        LaunchedEffect(player, playerApi) { gps.watchPlayback(player, playerApi) }
        LaunchedEffect(player) { gps.levelLoudness(player) }
        PlaybackSessionHeartbeat(gps, player, playerApi)
        dev.kobbler.app.ui.player.RouteDownloadsThroughProxy(gps, player, playerApi)
    }

    // Report it without being asked: by the time somebody thinks to press a
    // button the useful context is a screenshot at best.
    if (playerApi != null) {
        LaunchedEffect(gps.loadingError) {
            gps.loadingError?.let { gps.submitReport(playerApi, it) }
        }
    }

    if (onToggleFullscreen != null) SyncPlaybackFullscreen(gps.isFullscreen, isFullscreen, onToggleFullscreen)

    // Back button: fullscreen video → mini player (if playing) or dismiss (if paused).
    // Not on TV: the mini player's controls are tap-only and it carries no focus target,
    // so shrinking into it strands playback somewhere the remote can never reach again.
    BackHandler(enabled = gps.isFullscreen) {
        if (player != null) gps.back(player, playerApi!!, formFactor, scope)
    }
    // Only plain Home leaves the app; any other tab steps back to it first.
    BackHandler(enabled = nav.current != Destination.Tab.Home && !gps.isFullscreen) {
        nav.goBack() || nav.backFromRail()
    }

    if (api == null) return

    // Check for app updates via kobup on-device app
    var availableUpdate by remember { mutableStateOf<dev.kobbler.app.data.AppUpdate?>(null) }
    LaunchedEffect(Unit) {
        availableUpdate = dev.kobbler.app.data.KobupUpdater.checkForUpdate()
    }

    CompositionLocalProvider(dev.kobbler.app.ui.player.LocalGlobalPlayerState provides gps) {
        Column(Modifier.fillMaxSize().then(if (formFactor == FormFactor.Desktop) Modifier.arrowsMoveFocus() else Modifier)) {
            dev.kobbler.app.ui.components.UpdateBanner(update = availableUpdate)
            val liveUpdatesPaused by api.liveUpdatesPaused.collectAsState(false)
            dev.kobbler.app.ui.components.LiveUpdatesPill(
                paused = liveUpdatesPaused && !gps.isFullscreen && !isNonVideoPlayerScreen,
                onRetry = api::retryLiveUpdates,
            )

            Box(Modifier.fillMaxSize().weight(1f)) {
            // Reader-type destinations (audiobook, book, comic) take the whole screen
            // instead of overlaying the scaffold. Stacking the scaffold underneath
            // leaks taps and TV-remote focus into hidden screens; replacing it avoids
            // both. The `player` instance is hoisted above this branch so audio
            // continues uninterrupted across the swap.
            // Everything the scaffold is covered by, in paint order. A covered layer stays
            // composed (the player must keep running) so it has to leave focus traversal
            // explicitly, or the D-pad walks into controls nobody can see.
            val scaffoldCovered = gps.isFullscreen || gps.castCoversPage || gps.loadingError != null || gps.streamPicker != null
            val failureOverPage = gps.loadingError != null && !gps.failureShowsInPlayer(hasPlayer = player != null)
            if (isNonVideoPlayerScreen) {
                FocusScopeHost(id = nav.current) {
                    CompositionLocalProvider(dev.kobbler.app.ui.player.LocalSharedAudioPlayer provides audio) {
                        PlayerContent(nav, api, formFactor, onToggleFullscreen, isFullscreen)
                    }
                }
            } else {
                // Composed but unpainted under the player: anything it repaints holds an
                // adaptive-refresh panel at 60Hz, and 24fps film judders there.
                // Derived: a cast session is replaced with a fresh copy on every position update.
                val casting by remember(gps) { derivedStateOf { gps.castSession != null } }
                val coveredByPlayer = rememberPlayerCoversScreen(
                    gps.isFullscreen && player != null && gps.isActive && !casting,
                )
                Box(Modifier.focusInert(scaffoldCovered).hiddenWhenCovered(coveredByPlayer)) {
                    CompositionLocalProvider(LocalCoveredByPlayer provides coveredByPlayer) {
                        when (formFactor) {
                            FormFactor.Phone -> MobileScaffold(nav, navConfig, api, formFactor, player, gps, serverUrl = auth.apiUrl ?: "", onLogout = { auth.logout() })
                            FormFactor.TV, FormFactor.Desktop -> DesktopScaffold(nav, navConfig, api, formFactor, player, gps, onToggleFullscreen, isFullscreen, serverUrl = auth.apiUrl ?: "", onLogout = { auth.logout() })
                        }
                    }
                }
            }

            // Single persistent video surface — stays in the tree, resized in place.
            // No movableContentOf, no re-parenting, no SurfaceView Z-order issues.
            // miniBottomInset reserves room above the phone bottom-nav so the mini
            // player snaps above it (and not over it).
            if (player != null && gps.showsPlayerSurface) {
                val bottomNavHeight = KobPhoneBottomBarHeight +
                    kobChromeInsets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
                val miniBottomInset = if (
                    formFactor == FormFactor.Phone &&
                    nav.current is Destination.Tab &&
                    !gps.isFullscreen
                ) bottomNavHeight else 0.dp
                // Only what fills the screen owns focus; the mini player is a passenger on
                // whatever screen is behind it and must not steal entry focus from it.
                FocusScopeHost(id = "video-surface", restoreEnabled = gps.isFullscreen || gps.castCoversPage) {
                    Box(Modifier.focusInert(failureOverPage || gps.streamPicker != null)) {
                        PersistentVideoSurface(
                            player = player,
                            state = gps,
                            api = playerApi ?: api,
                            formFactor = formFactor,
                            onToggleFullscreen = onToggleFullscreen,
                            isFullscreen = isFullscreen,
                            scope = scope,
                            miniBottomInset = miniBottomInset,
                            onOpenGuide = {
                                gps.stop(player, playerApi ?: api, scope)
                                nav.navigate(Destination.Tab.LiveTv)
                            },
                        )
                    }
                }
            }

            dev.kobbler.app.ui.player.StreamPickerHost(gps, api)

            dev.kobbler.app.ui.detail.ToastOverlay(
                gps.castNotice,
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding(),
            )

            // A failure with no fullscreen player to hold it — the start died before one
            // opened, or it was playing small — takes the player's place.
            if (failureOverPage) {
                FocusScopeHost(id = "playback-error") {
                    dev.kobbler.app.ui.player.PlaybackFailureStage(gps, player, playerApi ?: api)
                }
            }
        } // Box
        } // Column
    }
}

// -- Section ↔ Tab mapping (Section enum is the new design system primitive;
// Destination.Tab is the navigation primitive). Both lists are static. --

internal val Destination.Tab.section: Section get() = when (this) {
    Destination.Tab.Home -> Section.Home
    Destination.Tab.Discover -> Section.Discover
    Destination.Tab.Movies -> Section.Movies
    Destination.Tab.TvShows -> Section.Tv
    Destination.Tab.Sports -> Section.Sports
    Destination.Tab.Books -> Section.Books
    Destination.Tab.Audiobooks -> Section.Audio
    Destination.Tab.LiveTv -> Section.LiveTv
    Destination.Tab.Iptv -> Section.Iptv
    Destination.Tab.Watchlist -> Section.Watchlist
    Destination.Tab.Downloads -> Section.Downloads
    Destination.Tab.Offline -> Section.Offline
    Destination.Tab.Calendar -> Section.Calendar
    Destination.Tab.Settings -> Section.Settings
    Destination.Tab.Activity -> Section.Activity
    Destination.Tab.Library -> Section.Library
    Destination.Tab.More -> Section.More
}

internal fun tabForSection(section: Section): Destination.Tab = when (section) {
    Section.Home -> Destination.Tab.Home
    Section.Discover -> Destination.Tab.Discover
    Section.Movies -> Destination.Tab.Movies
    Section.Tv -> Destination.Tab.TvShows
    Section.Sports -> Destination.Tab.Sports
    Section.Books -> Destination.Tab.Books
    Section.Audio -> Destination.Tab.Audiobooks
    Section.LiveTv -> Destination.Tab.LiveTv
    Section.Iptv -> Destination.Tab.Iptv
    Section.Watchlist -> Destination.Tab.Watchlist
    Section.Downloads -> Destination.Tab.Downloads
    Section.Offline -> Destination.Tab.Offline
    Section.Calendar -> Destination.Tab.Calendar
    Section.Settings -> Destination.Tab.Settings
    Section.Activity -> Destination.Tab.Activity
    Section.Library -> Destination.Tab.Library
    Section.More -> Destination.Tab.More
}

/**
 * Which rail row reads as selected.
 *
 * On the rail this is the row the D-pad is on, not the tab that is loaded: navigation is
 * debounced by [SidebarNavDebounceMs], and deriving the highlight from the committed tab
 * put that whole delay between pressing down and the row lighting up — the selection
 * looked like it arrived late rather than the screen behind it. Off the rail there is no
 * pending selection, so the committed tab is the answer.
 */
internal fun railSelection(
    onRail: Boolean,
    sidebarIdx: Int,
    tabs: List<Destination.Tab>,
    currentTab: Destination.Tab,
): Section = if (onRail) {
    tabs.getOrNull(sidebarIdx)?.section ?: currentTab.section
} else {
    currentTab.section
}

internal fun sidebarItemsFor(tabs: List<Destination.Tab>): List<SidebarItem> =
    tabs.map { SidebarItem(section = it.section, label = it.title, icon = it.icon) }

// -- Mobile scaffold --

@Composable
internal fun MobileScaffold(nav: NavigationState, navConfig: NavConfig, api: KobblerApi, formFactor: FormFactor, player: dev.kobbler.kobplayer.Player?, gps: GlobalPlayerState, serverUrl: String = "", onLogout: () -> Unit = {}) {
    FollowUnread(nav, api)
    val isTabScreen = nav.current is Destination.Tab
    var showSearch by nav::searchOpen
    val tabStates = rememberSaveableStateHolder()
    val currentSection = nav.currentTab.section

    if (showSearch) {
        dev.kobbler.app.ui.dashboard.SearchOverlay(
            api = api,
            scope = nav.searchScope,
            onScopeChange = { nav.searchScope = it },
            scopes = searchScopesFor(navConfig),
            session = nav.searchSession,
            query = nav.searchQuery,
            onDismiss = { showSearch = false },
            onResultClick = { result -> navigateToSearchResult(nav, result) },
            onDiscoverItemClick = { item -> nav.navigateFromSearch(discoverItemDestination(item)) },
            onBrowse = nav::openDiscoverListFromSearch.takeUnless { LocalAuthState.current.isKids },
            formFactor = formFactor,
        )
        return
    }

    CompositionLocalProvider(LocalSection provides currentSection) {
        Column(Modifier.fillMaxSize()) {
            // Consumed once here so every screen below — top bar included — clears a
            // long-edge cutout in landscape without each of them knowing about it.
            val density = androidx.compose.ui.platform.LocalDensity.current
            var contentWidthDp by remember { mutableStateOf(0.dp) }
            val adaptiveSpacing = remember(contentWidthDp) { phoneDimens(KobappDimensDefault, contentWidthDp) }
            Box(
                Modifier
                    .weight(1f)
                    .windowInsetsPadding(kobChromeInsets.only(WindowInsetsSides.Horizontal))
                    .onSizeChanged { size -> contentWidthDp = with(density) { size.width.toDp() } },
            ) {
                CompositionLocalProvider(LocalKobappDimens provides adaptiveSpacing) {
                    ScreenContent(
                        nav, api, formFactor, player, gps, tabStates,
                        onSearchClick = { nav.openSearch() },
                        navConfig = navConfig,
                        serverUrl = serverUrl, onLogout = onLogout,
                    )
                }
            }

            if (isTabScreen) {
                KobPhoneBottomBar(
                    tabs = navConfig.bottomBarTabs,
                    active = navConfig.barTabFor(nav.currentTab),
                    unread = nav.unread,
                    onSearch = { nav.openSearch() },
                    onSelect = nav::navigate,
                )
            }
        }
    }
}

// -- Desktop/TV scaffold --

private enum class Zone { Sidebar, Content }

private const val SIDEBAR_SEARCH_IDX = -1
private const val SidebarNavDebounceMs = 300L
private const val NothingToFocusMs = 500L

private val RailPinnedFrom = 1100.dp

@Composable
internal fun DesktopScaffold(
    nav: NavigationState,
    navConfig: NavConfig,
    api: KobblerApi,
    formFactor: FormFactor,
    player: dev.kobbler.kobplayer.Player?,
    gps: GlobalPlayerState,
    onToggleFullscreen: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
    serverUrl: String = "",
    onLogout: () -> Unit = {},
) {
    FollowUnread(nav, api)
    var zone by remember { mutableStateOf(Zone.Content) }
    val backInterceptors = LocalBackInterceptors.current
    val allSidebarTabs = remember(navConfig, formFactor) { navConfig.sidebarTabs(formFactor) }
    // What the account leads to is lit as the account on a TV, and on a desktop as nothing.
    val railIdxOf = { tab: Destination ->
        allSidebarTabs.indexOf(tab).let { if (it < 0 && formFactor == FormFactor.TV) allSidebarTabs.lastIndex else it }
    }
    var sidebarIdx by remember(allSidebarTabs) {
        val onSearch = formFactor == FormFactor.TV && nav.searchOpen
        mutableStateOf(if (onSearch) SIDEBAR_SEARCH_IDX else railIdxOf(nav.currentTab))
    }
    // Walking up the rail to Search previews every tab on the way, and a pause on one
    // commits it; search is scoped to the page the viewer actually left.
    var railOrigin by remember { mutableStateOf(nav.currentTab) }
    LaunchedEffect(zone) { if (zone == Zone.Sidebar) railOrigin = nav.currentTab }
    val rootFocus = remember { FocusRequester() }
    val arrows = LocalArrowInterceptors.current
    val focusManager = LocalFocusManager.current
    var showSearch by nav::searchOpen
    val tabStates = rememberSaveableStateHolder()
    val pageFocus = remember { PageFocusReturn() }
    val pageWheel = remember { PageWheel() }
    var barFocused by remember { mutableStateOf(false) }
    var anyFocus by remember { mutableStateOf(false) }
    val keyScope = rememberCoroutineScope()

    val current = nav.current
    val isDetailScreen = remember(current) {
        current is Destination.MovieDetail || current is Destination.TvShowDetail || current is Destination.EpisodeDetail || current is Destination.BookDetail ||
            current is Destination.AuthorDetail || current is Destination.SeriesDetail || current is Destination.DiscoverItemDetail ||
            current is Destination.PersonDetail || current is Destination.IptvChannelDetail || current is Destination.Profile || current is Destination.WatchHistory || current is Destination.Menu || current is Destination.HomeRows || current is Destination.DiscoverPerson || current is Destination.DiscoverList ||
            current is Destination.LiveChannelDetail || current is Destination.LiveRecordingDetail ||
            current is Destination.LiveSeriesRuleDetail
    }
    val headed = current is Destination.Profile || current is Destination.WatchHistory || current is Destination.Menu ||
        current is Destination.HomeRows || current is Destination.DiscoverList || current is Destination.LiveSeriesRuleDetail
    val tvMode = formFactor == FormFactor.TV
    // The TV sidebar pins a Search row above the tabs. It is not a Destination.Tab, so
    // it sits at index -1 rather than in allSidebarTabs — every sidebarIdx → tab lookup
    // below stays a plain index into that list.
    val minSidebarIdx = if (tvMode) SIDEBAR_SEARCH_IDX else 0

    // On TV search is a page in the content pane rather than a modal over the whole app:
    // the rail stays visible, so what its Search row says is selected and what is on
    // screen cannot drift apart. Every other form factor opens it over the app as before.
    val searchInline = tvMode
    val closeSearch = {
        showSearch = false
        sidebarIdx = railIdxOf(nav.currentTab)
    }
    val showSearchPage = {
        showSearch = true
        if (tvMode) {
            sidebarIdx = SIDEBAR_SEARCH_IDX
            // The page holds its own focus like any other content; leaving the machine in
            // Sidebar would swallow every key before the search field saw it.
            zone = Zone.Content
        }
    }
    // Search asked for on a page goes back to what asked for it, and search stepped onto in the menu to the menu.
    var searchOverPage by remember { mutableStateOf(false) }
    val openSearch = {
        searchOverPage = zone == Zone.Content
        nav.openSearch()
        showSearchPage()
    }
    val searchUi: @Composable () -> Unit = {
        dev.kobbler.app.ui.dashboard.SearchOverlay(
            api = api,
            scope = nav.searchScope,
            onScopeChange = { nav.searchScope = it },
            scopes = searchScopesFor(navConfig),
            session = nav.searchSession,
            query = nav.searchQuery,
            onDismiss = closeSearch,
            onResultClick = { result ->
                navigateToSearchResult(nav, result)
                zone = Zone.Content
            },
            onDiscoverItemClick = { item ->
                nav.navigateFromSearch(discoverItemDestination(item))
                zone = Zone.Content
            },
            onBrowse = if (LocalAuthState.current.isKids) null else { filter ->
                nav.openDiscoverListFromSearch(filter)
                zone = Zone.Content
            },
            formFactor = formFactor,
            autoFocusQuery = !searchInline || zone == Zone.Content,
        )
    }
    if (showSearch && !searchInline) {
        searchUi()
        return
    }

    // One implementation for both delivery paths. Android sends BACK either as a key
    // event or through OnBackPressedDispatcher depending on the device's predictive-back
    // config, and the key path only arrives when something in Compose holds focus. A
    // screen that failed to place entry focus therefore reached neither handler and the
    // press fell through to the Activity, which finished — the Live TV tab did exactly
    // that whenever its guide had no focusable row.
    val handleBack: () -> Boolean = handleBack@{
        when {
            backInterceptors.consume() -> true
            showSearch -> {
                closeSearch()
                zone = if (tvMode && !searchOverPage) Zone.Sidebar else Zone.Content
                true
            }
            zone == Zone.Sidebar -> {
                if (nav.backFromRail()) {
                    sidebarIdx = railIdxOf(Destination.Tab.Home)
                    zone = Zone.Content
                    true
                } else {
                    false
                }
            }
            isDetailScreen || nav.depth > 1 -> {
                nav.goBack()
                if (nav.searchOpen) showSearchPage()
                true
            }
            else -> {
                sidebarIdx = railIdxOf(nav.currentTab)
                zone = Zone.Sidebar
                true
            }
        }
    }

    // Disabled exactly where [handleBack] would decline, so the last press still leaves
    // the app rather than trapping the viewer at the rail.
    BackHandler(
        enabled = !gps.isFullscreen &&
            !(zone == Zone.Sidebar && nav.current == Destination.Tab.Home && !showSearch),
    ) { handleBack() }

    // Navigating a Tab clears the stack, so every rail step tears the current screen down
    // and refetches the next one from scratch. Holding the D-pad across the rail did that
    // once per row; settle first, then navigate. The highlight itself stays immediate.
    // A tab entered from the rail starts on its top row. What it remembered is where the
    // viewer was last time, which in a browse tab is usually a row below Continue Watching.
    val focusStore = LocalFocusScopeStore.current
    val commitSidebarIdx = {
        val tab = allSidebarTabs.getOrNull(sidebarIdx)
        if (tab != null && sidebarIdx != railIdxOf(nav.currentTab)) {
            focusStore.forget(tab.title)
            nav.navigate(tab)
        }
    }
    // The guard on the current tab is what keeps this from re-navigating on the
    // Zone.Content → Zone.Sidebar handoffs, which assign sidebarIdx purely to sync the
    // highlight to where the viewer already is. First composition is covered by seeding
    // sidebarIdx from the stack: the reader and audiobook player replace this scaffold,
    // so leaving one composes it afresh deep inside a tab.
    LaunchedEffect(sidebarIdx) {
        delay(SidebarNavDebounceMs)
        commitSidebarIdx()
    }

    val openFromAccount = { dest: Destination ->
        showSearch = false
        sidebarIdx = railIdxOf(dest)
        nav.navigate(dest)
        zone = Zone.Content
    }
    val accountOpens = AccountOpens(
        tab = openFromAccount,
        notifications = { openFromAccount(Destination.Tab.Activity); nav.activityTab.value = ActivityTab.Notifications },
        activity = { openFromAccount(Destination.Tab.Activity); nav.activityTab.value = ActivityTab.History },
        wanted = { tab -> nav.wantedTab.value = tab; openFromAccount(Destination.Tab.Downloads) },
        profile = { openFromAccount(Destination.Profile) },
        signOut = onLogout,
    )
    val account: @Composable () -> Unit = { AccountButton(nav, api, navConfig.menuTabs, accountOpens) }
    val toggleFullscreen: (() -> Unit)? = onToggleFullscreen?.let { toggle ->
        {
            toggle()
            keyScope.launch { pageFocus.returnFocus() }
        }
    }
    val barFocus = Modifier.onFocusChanged { barFocused = it.hasFocus }
    val tabTopBar: (@Composable () -> Unit)? = if (tvMode) null else {
        { KobTopBar(barFocus, isFullscreen, openSearch, toggleFullscreen, account) }
    }

    val sidebarItems = remember(allSidebarTabs) { sidebarItemsFor(allSidebarTabs - Destination.Tab.More) }
    val sidebarProfile = LocalAuthState.current.currentProfile
    val currentSection = nav.currentTab.section
    val selectedSection = railSelection(zone == Zone.Sidebar, sidebarIdx, allSidebarTabs, allSidebarTabs.getOrNull(railIdxOf(nav.currentTab)) ?: nav.currentTab)

    CompositionLocalProvider(LocalSection provides currentSection, LocalPageWheel provides pageWheel) {
        // The rail slides the content sideways rather than sharing a Row with it.
        // Sharing a Row re-measured the content to ~85% width on expand, which squashed
        // the section selectors into tall thin columns. Translating keeps the layout
        // identical and pushes the right edge off-screen instead — the left of a row
        // (index, section title) is the part worth keeping visible.
        var windowWidth by remember { mutableStateOf(0.dp) }
        // As on the web: named where there is room, and back to icons beside a title's own page.
        val railPinned = formFactor == FormFactor.Desktop && windowWidth >= RailPinnedFrom && !isDetailScreen
        val railWidth = when {
            tvMode -> KobappTheme.dimens.sidebarTv
            railPinned -> KobappTheme.dimens.sidebarExpanded
            else -> KobappTheme.dimens.sidebarCollapsed
        }
        val railPx = with(androidx.compose.ui.platform.LocalDensity.current) { railWidth.roundToPx() }
        // Measured rather than re-animated, so the shift tracks KobSidebar's own
        // expand animation exactly instead of a second copy of it drifting.
        // Read only from the offset lambda below: the size callback fires on every frame
        // of KobSidebar's width tween, and a composition-level read of it recomposed the
        // whole scaffold ~15 times per open.
        val sidebarPx = remember { mutableIntStateOf(railPx) }
        val windowDensity = androidx.compose.ui.platform.LocalDensity.current
        Box(modifier = Modifier.fillMaxSize().wheelTurns(pageWheel).onSizeChanged { windowWidth = with(windowDensity) { it.width.toDp() } }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(rootFocus)
                    // Focus coming in from above the scaffold stops at this box, which shows
                    // nothing and leads nowhere: the page takes it from there.
                    .onFocusChanged {
                        anyFocus = it.hasFocus
                        if (it.isFocused && zone == Zone.Content) keyScope.launch { pageFocus.returnFocus() }
                    }
                    .focusable()
                    .trackConfirmRelease()
                    .backInput(handleBack)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        if (event.key == Key.Search || (event.key == Key.K && (event.isCtrlPressed || event.isMetaPressed))) {
                            openSearch()
                            return@onPreviewKeyEvent true
                        }
                        when (zone) {
                            Zone.Sidebar -> when (event.key) {
                                // Stepping onto a row shows it, Search included — the rail
                                // is a live selector, not a menu you commit to.
                                Key.DirectionUp -> {
                                    if (sidebarIdx > minSidebarIdx) {
                                        sidebarIdx--
                                        if (sidebarIdx < 0) {
                                            searchOverPage = false
                                            nav.openSearch(from = railOrigin)
                                        } else {
                                            showSearch = false
                                        }
                                    }
                                    true
                                }
                                Key.DirectionDown -> {
                                    if (sidebarIdx < allSidebarTabs.lastIndex) {
                                        sidebarIdx++
                                        showSearch = false
                                    }
                                    true
                                }
                                Key.DirectionRight -> {
                                    commitSidebarIdx()
                                    zone = Zone.Content
                                    true
                                }
                                // Right steps back into whatever page is open; selecting a row
                                // goes to that tab's root, even the tab the page was opened from.
                                Key.Enter, Key.DirectionCenter -> {
                                    allSidebarTabs.getOrNull(sidebarIdx)?.let { if (it != nav.current) nav.navigate(it) }
                                    zone = Zone.Content
                                    true
                                }
                                else -> false
                            }
                            Zone.Content -> {
                                val dir = when (event.key) {
                                    Key.DirectionLeft -> FocusDirection.Left
                                    Key.DirectionRight -> FocusDirection.Right
                                    Key.DirectionUp -> FocusDirection.Up
                                    Key.DirectionDown -> FocusDirection.Down
                                    else -> null
                                }
                                when {
                                    // Back to where the viewer came up from, rather than
                                    // whatever happens to sit nearest below the control.
                                    dir == FocusDirection.Down && barFocused -> {
                                        keyScope.launch { pageFocus.returnFocus() }
                                        true
                                    }
                                    dir != null && arrows.consume(event.key) -> true
                                    dir != null -> {
                                        val moved = focusManager.moveFocus(dir)
                                        when {
                                            moved -> true
                                            event.key == Key.DirectionLeft -> {
                                                sidebarIdx = railIdxOf(nav.currentTab)
                                                zone = Zone.Sidebar
                                                rootFocus.requestFocus()
                                                true
                                            }
                                            // Preview runs root-first, so consuming a key we
                                            // couldn't act on stopped the focused element from
                                            // ever handling it — which is how a pinned top bar
                                            // became a dead end.
                                            else -> false
                                        }
                                    }
                                    else -> false
                                }
                            }
                        }
                    },
            ) {
                // Sidebar: KobSidebar handles its own collapsed/expanded animation.
                // Block Compose focus so Tab key / moveFocus skips it — sidebar
                // navigation is driven entirely by the Zone state machine above.
                // canFocus=false alone only deactivates this Box; its children stayed
                // reachable, which is how D-pad on a detail screen ended up walking
                // down the sidebar instead of the content.
                Box(
                    Modifier
                        .zIndex(1f)
                        .onSizeChanged { sidebarPx.intValue = it.width }
                        .focusInert(true),
                ) {
                    KobSidebar(
                        items = sidebarItems,
                        active = selectedSection,
                        expanded = railPinned || zone == Zone.Sidebar,
                        tvMode = tvMode,
                        profile = sidebarProfile,
                        searchSelected = showSearch || (tvMode && zone == Zone.Sidebar && sidebarIdx == SIDEBAR_SEARCH_IDX),
                        onSelect = { section ->
                            val tab = tabForSection(section)
                            showSearch = false
                            sidebarIdx = railIdxOf(tab)
                            nav.navigate(tab)
                            zone = Zone.Content
                        },
                        onSearchClick = if (tvMode) openSearch else null,
                        unread = nav.unread,
                    )
                }

                // Adaptive card sizing: measure content width, compute card sizes.
                // No BoxWithConstraints (subcomposition breaks focus traversal).
                val baseSpacing = KobappTheme.dimens
                val density = androidx.compose.ui.platform.LocalDensity.current
                var contentWidthDp by remember { mutableStateOf(0.dp) }
                val adaptiveSpacing = remember(contentWidthDp, baseSpacing, formFactor) {
                    wideDimens(baseSpacing, contentWidthDp, tv = formFactor == FormFactor.TV)
                }

                CompositionLocalProvider(LocalKobappDimens provides adaptiveSpacing) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(start = railWidth)
                            .offset { IntOffset((sidebarPx.intValue - railPx).coerceAtLeast(0), 0) }
                            .onSizeChanged { size -> contentWidthDp = with(density) { size.width.toDp() } },
                    ) {
                        // Home draws the bar itself, over its hero.
                        val pageBar = tabTopBar?.takeIf { (!isDetailScreen || headed) && current != Destination.Tab.Home }
                        Box(Modifier.fillMaxSize().weight(1f)) {
                            UnderTopBar(bar = pageBar) {
                                // Content keeps its focus while the rail is open — screens
                                // claim entry focus whenever their data lands — but it must
                                // not advertise it behind a menu the viewer is still in.
                                CompositionLocalProvider(LocalTvFocusDecor provides (zone == Zone.Content)) {
                                    if (showSearch) {
                                        searchUi()
                                    } else {
                                        ScreenContent(
                                            nav, api, formFactor, player, gps, tabStates,
                                            navConfig = navConfig,
                                            contentActive = zone == Zone.Content,
                                            onSearchClick = openSearch,
                                            homeTopBar = tabTopBar,
                                            pageFocus = pageFocus,
                                            serverUrl = serverUrl,
                                            onLogout = onLogout,
                                        )
                                    }
                                }
                            }
                            // A title's picture runs up under the bar, whose first corner is the page's own way back.
                            if (isDetailScreen && !headed && !tvMode) {
                                KobTopBar(barFocus, isFullscreen, openSearch, toggleFullscreen, account, startRoom = BackButtonSize + KobappTheme.dimens.s3)
                            }
                        }
                    }
                }
            }

        }
    }

    // Root only takes focus for the sidebar, which the Zone machine drives directly.
    // Content screens hold their own focus — re-grabbing it here is what used to leave
    // them with nothing focused. Key events still reach the machine either way:
    // onPreviewKeyEvent on the root sees a focused descendant's keys before it does.
    LaunchedEffect(nav.current, zone, showSearch) {
        if (zone == Zone.Sidebar) rootFocus.requestFocus()
    }
    // A page with nothing to focus, an empty list say, would leave the remote's keys with nowhere to go.
    LaunchedEffect(anyFocus, nav.current, zone) {
        if (!tvMode || anyFocus || zone == Zone.Sidebar) return@LaunchedEffect
        delay(NothingToFocusMs)
        rootFocus.requestFocus()
    }
}

// -- Search result navigation --

private fun discoverItemDestination(item: dev.kobbler.app.data.DiscoverItem): Destination =
    item.libraryId?.let { libraryDestination(item.mediaType, it) }
        ?: Destination.DiscoverItemDetail(item.mediaType, item.provider, item.providerId)

private fun personDestination(member: CastMember): Destination? =
    member.personId?.let(Destination::PersonDetail) ?: member.tmdbId?.let(Destination::DiscoverPerson)

private fun creditDestination(credit: FilmographyCredit): Destination =
    credit.libraryId?.let { libraryDestination(credit.mediaType, it) }
        ?: Destination.DiscoverItemDetail(credit.mediaType, "tmdb", credit.providerId)

private fun libraryDestination(mediaType: String, libraryId: String): Destination? = when (mediaType) {
    "movie" -> Destination.MovieDetail(libraryId)
    "tv" -> Destination.TvShowDetail(libraryId)
    "book" -> Destination.BookDetail(libraryId)
    else -> null
}

private fun navigateContinueItem(
    nav: NavigationState,
    gps: GlobalPlayerState,
    item: dev.kobbler.app.data.ContinueItem,
    autoPlay: Boolean = true,
) {
    val link = item.link ?: return
    // Raise the player before the detail page it plays from. The detail screen still
    // resolves the episode and creates the session, but that work now happens behind a
    // player that is already up rather than in front of one that arrives late.
    val isVideo = link.startsWith("/movies/") || link.startsWith("/tv/") || link.startsWith("/sports/")
    if (isVideo && autoPlay) {
        gps.beginPreparing(
            id = link,
            newTitle = item.title,
            newSubtitle = item.subtitle,
            newPosterUrl = item.imageUrl,
            newLogoUrl = item.logoUrl,
            stream = false,
        )
    }
    val destination = when (val d = linkDestination(link, autoPlay)) {
        is Destination.BookDetail if autoPlay -> when (item.mediaType) {
            dev.kobbler.app.data.MediaType.Audiobook -> Destination.AudiobookPlayer(d.bookId)
            else -> Destination.BookReader(d.bookId)
        }
        else -> d
    }
    destination?.let(nav::navigate)
}

/** The loading screen covers the page, its error included, until the page starts the title. */
@Composable
private fun LowerShellOnFailure(gps: GlobalPlayerState, page: Async<*>, raised: Boolean) {
    LaunchedEffect(page) { if (raised && page is Async.Error) gps.cancelPreparing() }
}

private fun navigateToSearchResult(nav: NavigationState, result: dev.kobbler.app.data.SearchResult) {
    when (result.type) {
        "movie" -> nav.navigateFromSearch(Destination.MovieDetail(result.id))
        "tv_show" -> nav.navigateFromSearch(Destination.TvShowDetail(result.id))
        "tv_season" -> nav.navigateFromSearch(Destination.TvShowDetail(result.showId ?: result.id, seasonId = result.id))
        "tv_episode" -> nav.navigateFromSearch(Destination.TvShowDetail(result.id, isEpisodeId = true))
        "book" -> nav.navigateFromSearch(Destination.BookDetail(result.id))
        "author" -> nav.navigateFromSearch(Destination.AuthorDetail(result.id))
        "series" -> nav.navigateFromSearch(Destination.SeriesDetail(result.id))
        "person" -> nav.navigateFromSearch(Destination.PersonDetail(result.id))
        dev.kobbler.app.ui.dashboard.LiveChannelResultType -> nav.navigateFromSearch(Destination.LiveChannelDetail(result.id))
        dev.kobbler.app.ui.dashboard.IptvChannelResultType -> nav.navigateFromSearch(Destination.IptvChannelDetail(result.id))
        else -> {}
    }
}

// -- Screen content router --
//
// Tab screens stay composed while detail screens overlay on top, preserving
// scroll positions when navigating to a detail and back.

@Composable
private fun ScreenContent(
    nav: NavigationState,
    api: KobblerApi,
    formFactor: FormFactor,
    player: dev.kobbler.kobplayer.Player?,
    gps: GlobalPlayerState,
    stateHolder: SaveableStateHolder,
    modifier: Modifier = Modifier,
    contentActive: Boolean = true,
    onSearchClick: (() -> Unit)? = null,
    navConfig: NavConfig = defaultNavConfig,
    serverUrl: String = "",
    onLogout: () -> Unit = {},
    homeTopBar: (@Composable () -> Unit)? = null,
    pageFocus: PageFocusReturn? = null,
) {
    val isOnDetail = nav.current !is Destination.Tab
    // The player paints over the whole scaffold and takes it out of focus traversal
    // while it is up. A page that first composed under it never got entry focus, so
    // uncovering has to be a restore trigger as well.
    val titleLinks = remember(nav) {
        TitleLinks(
            openPerson = { member -> personDestination(member)?.let(nav::navigate) },
            openTitle = { nav.navigate(discoverItemDestination(it)) },
        )
    }
    val covered = gps.isFullscreen || gps.castCoversPage || gps.loadingError != null || gps.streamPicker != null
    Box(Modifier.fillMaxSize()) {
        // Only the visible layer is composed. Keeping the tab alive under a detail screen
        // left every card behind it a live D-pad target, and neither containment option
        // works there: canFocus=false doesn't cover descendants, while cancelling entry
        // aborts the whole focus search (the covered tab is a candidate in most
        // directions, so moveFocus just returned false and the D-pad went dead).
        // SaveableStateProvider is what preserves scroll/selection across the visit. Its
        // holder is the scaffold's, since search replaces this whole composable.
        if (!isOnDetail) {
            stateHolder.SaveableStateProvider(nav.currentTab.title) {
                FocusScopeHost(id = nav.currentTab.title, restoreEnabled = contentActive && !covered) {
                    pageFocus?.Track()
                    SingleTabContent(nav.currentTab, nav, api, player, gps, formFactor, modifier, navConfig, onSearchClick, serverUrl, onLogout, homeTopBar, isActive = true)
                }
            }
        }
        if (isOnDetail) {
            // Per stack entry: a page pushed over one for the same title, as the TV launcher's
            // Watch Next row does, would otherwise inherit its state and never act on its own
            // autoplay intent.
            key(nav.currentPage) {
                stateHolder.SaveableStateProvider(nav.currentPage) {
                    Box(Modifier.fillMaxSize()) {
                        FocusScopeHost(id = nav.current, restoreEnabled = contentActive && !covered) {
                            pageFocus?.Track()
                            CompositionLocalProvider(LocalTitleLinks provides titleLinks) {
                                DetailContent(nav, api, formFactor, player, gps, modifier)
                            }
                        }
                    }
                }
            }
        }
        ForgetClosedPages(nav, stateHolder)
    }
}

/** A page keeps its place for as long as Back can return to it. */
@Composable
private fun ForgetClosedPages(nav: NavigationState, stateHolder: SaveableStateHolder) {
    val open = nav.openPages
    val kept = remember { mutableSetOf<String>() }
    LaunchedEffect(open) {
        (kept - open.toSet()).forEach(stateHolder::removeState)
        kept.clear()
        kept += open
    }
}

@Composable
private fun SingleTabContent(
    tab: Destination.Tab,
    nav: NavigationState,
    api: KobblerApi,
    player: dev.kobbler.kobplayer.Player?,
    gps: GlobalPlayerState,
    formFactor: FormFactor,
    modifier: Modifier,
    navConfig: NavConfig,
    onSearchClick: (() -> Unit)?,
    serverUrl: String,
    onLogout: () -> Unit,
    homeTopBar: (@Composable () -> Unit)?,
    isActive: Boolean = true,
) {
    val playerScope = rememberCoroutineScope()
    val onBack: (() -> Unit)? = if (nav.depth > 1) ({ nav.goBack() }) else null
    // Browse screens carry no search bar; on a TV the header's search button is the only
    // way into search scoped to the section without a trip up the rail.
    val sectionSearch = onSearchClick.takeIf { formFactor == FormFactor.TV }
    when (tab) {
        is Destination.Tab.Home -> TabScreenWithTopBar(onBack, formFactor) {
            HomeScreen(
                api = api,
                formFactor = formFactor,
                modifier = modifier,
                isActive = isActive,
                menu = LocalAuthState.current.menu,
                onDiscoverItemClick = { item -> nav.navigate(discoverItemDestination(item)) },
                onLiveClick = { card -> openLiveCard(card, nav, player, gps, api, playerScope) },
                onUpcomingClick = { item -> linkDestination(item.link)?.let(nav::navigate) },
                onOpenSection = { nav.openTab(tabForSection(it)) },
                onSeeAll = nav::openDiscoverList,
                onRecentClick = { item ->
                    val linked = item.link?.let(::linkDestination)
                    when {
                        linked != null -> nav.navigate(linked)
                        item.itemType == "movie" -> nav.navigate(Destination.MovieDetail(item.id))
                        item.itemType == "episode" || item.itemType == "event" -> nav.navigate(Destination.TvShowDetail(item.id))
                        item.itemType == "book" -> nav.navigate(Destination.BookDetail(item.id))
                    }
                },
                onContinueClick = { item -> navigateContinueItem(nav, gps, item) },
                onContinueDetails = { item -> navigateContinueItem(nav, gps, item, autoPlay = false) },
                topBar = homeTopBar,
            )
        }
        is Destination.Tab.Discover -> {
            TabScreenWithTopBar(onBack, formFactor) {
                DiscoverScreen(
                    browse = nav.discoverPage,
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    menu = LocalAuthState.current.menu,
                    onItemClick = { item -> nav.navigate(discoverItemDestination(item)) },
                    onOpenList = nav::openDiscoverList,
                    onSearchClick = sectionSearch,
                )
            }
        }
        is Destination.Tab.Movies -> {
            TabScreenWithTopBar(onBack, formFactor) {
                MoviesScreen(
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    onMovieClick = { movie -> nav.navigate(Destination.MovieDetail(movie.id)) },
                    onMoviePlay = { movie -> nav.navigate(Destination.MovieDetail(movie.id, autoPlay = true)) },
                    onContinueClick = { item -> navigateContinueItem(nav, gps, item) },
                    onSearchClick = sectionSearch,
                )
            }
        }
        is Destination.Tab.TvShows, is Destination.Tab.Sports -> {
            val isSports = tab is Destination.Tab.Sports
            TabScreenWithTopBar(onBack, formFactor) {
                TvShowsScreen(
                    api = api,
                    sportsOnly = isSports,
                    modifier = modifier,
                    formFactor = formFactor,
                    onShowClick = { show -> nav.navigate(Destination.TvShowDetail(show.id)) },
                    onShowPlay = { show -> nav.navigate(Destination.TvShowDetail(show.id, autoPlay = true)) },
                    onContinueClick = { item -> navigateContinueItem(nav, gps, item) },
                    onSearchClick = sectionSearch,
                )
            }
        }
        is Destination.Tab.Books, is Destination.Tab.Audiobooks -> {
            val showAudiobooks = tab is Destination.Tab.Audiobooks
            TabScreenWithTopBar(onBack, formFactor) {
                BooksScreen(
                    api = api,
                    formFactor = formFactor,
                    audiobooksOnly = showAudiobooks,
                    modifier = modifier,
                    onBookClick = { book -> nav.navigate(Destination.BookDetail(book.id)) },
                    onContinueClick = { item -> navigateContinueItem(nav, gps, item) },
                    onAuthorClick = { authorId -> nav.navigate(Destination.AuthorDetail(authorId)) },
                    onSeriesClick = { seriesId -> nav.navigate(Destination.SeriesDetail(seriesId)) },
                    onSearchClick = sectionSearch,
                )
            }
        }
        is Destination.Tab.Iptv -> {
            TabScreenWithTopBar(onBack, formFactor) {
                dev.kobbler.app.ui.dashboard.IptvScreen(
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    isActive = isActive,
                    onChannelClick = { channel -> nav.navigate(Destination.IptvChannelDetail(channel.id)) },
                    onWatch = { channel -> dev.kobbler.app.ui.player.startIptvWatch(channel, player, gps, api, playerScope) },
                    onSearchClick = sectionSearch,
                )
            }
        }
        is Destination.Tab.LiveTv -> {
            TabScreenWithTopBar(onBack, formFactor) {
                dev.kobbler.app.ui.dashboard.LiveTvScreen(
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    isActive = isActive,
                    gps = gps,
                    onChannelClick = { channelId -> nav.navigate(Destination.LiveChannelDetail(channelId)) },
                    onWatch = { ch -> dev.kobbler.app.ui.player.startLiveWatch(ch, player, gps, api, playerScope) },
                    onRecordingClick = { recordingId -> nav.navigate(Destination.LiveRecordingDetail(recordingId)) },
                    onSeriesRulesClick = { nav.navigate(Destination.LiveSeriesRuleDetail(null)) },
                    onSeriesRule = if (api.canWant) { guideId -> nav.navigate(Destination.LiveSeriesRuleDetail(null, guideId)) } else null,
                    onSearchClick = sectionSearch,
                )
            }
        }
        is Destination.Tab.Watchlist -> {
            TabScreenWithTopBar(onBack, formFactor) {
                WatchlistScreen(
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    onOpenLink = { link -> linkDestination(link)?.let(nav::navigate) },
                    onContinueClick = { item -> navigateContinueItem(nav, gps, item) },
                    onSearchClick = sectionSearch,
                )
            }
        }
        is Destination.Tab.Downloads -> {
            TabScreenWithTopBar(onBack, formFactor) {
                dev.kobbler.app.ui.dashboard.WantedScreen(
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    tab = nav.wantedTab,
                    onItemClick = { item ->
                        when (item.kind) {
                            WantedKind.Movie -> nav.navigate(Destination.MovieDetail(item.id))
                            WantedKind.TvSeason -> item.showId?.let { nav.navigate(Destination.TvShowDetail(it, seasonId = item.id)) }
                            WantedKind.Book -> nav.navigate(Destination.BookDetail(item.id))
                        }
                    },
                    onDownloadClick = { target ->
                        when (target.mediaType) {
                            "movie" -> nav.navigate(Destination.MovieDetail(target.id))
                            "tv_show" -> nav.navigate(Destination.TvShowDetail(target.id))
                            else -> nav.navigate(Destination.BookDetail(target.id))
                        }
                    },
                )
            }
        }
        is Destination.Tab.Offline -> {
            TabScreenWithTopBar(onBack, formFactor) {
                dev.kobbler.app.ui.offline.OfflineScreen(
                    onOpenMovie = { nav.navigate(Destination.MovieDetail(it)) },
                    onOpenShow = { nav.navigate(Destination.TvShowDetail(it)) },
                    onOpenBook = { nav.navigate(Destination.BookDetail(it)) },
                    modifier = modifier,
                )
            }
        }
        is Destination.Tab.Calendar -> {
            TabScreenWithTopBar(onBack, formFactor) {
                dev.kobbler.app.ui.dashboard.CalendarScreen(
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    onItemClick = { item -> linkDestination(item.link)?.let(nav::navigate) },
                )
            }
        }
        is Destination.Tab.Settings -> {
            TabScreenWithTopBar(onBack, formFactor) {
                dev.kobbler.app.ui.dashboard.SettingsScreen(
                    serverUrl = serverUrl,
                    onLogout = onLogout,
                    modifier = modifier,
                    formFactor = formFactor,
                    onOpenProfile = { nav.navigate(Destination.Profile) },
                    onOpenWatchHistory = { nav.navigate(Destination.WatchHistory) },
                    onOpenMenu = { nav.navigate(Destination.Menu) },
                    onOpenHomeRows = { nav.navigate(Destination.HomeRows) }.takeIf { api.isAdmin },
                )
            }
        }
        is Destination.Tab.Activity -> {
            TabScreenWithTopBar(onBack, formFactor) {
                dev.kobbler.app.ui.dashboard.ActivityPage(
                    api = api,
                    modifier = modifier,
                    formFactor = formFactor,
                    tab = nav.activityTab,
                    onOpenLink = { link -> linkDestination(link)?.let(nav::navigate) },
                )
            }
        }
        is Destination.Tab.Library -> {
            TabScreenWithTopBar(onBack, formFactor) { LibraryHubScreen(api, navConfig.libraryTabs, nav::openTab, modifier) }
        }
        is Destination.Tab.More -> {
            TabScreenWithTopBar(onBack, formFactor) {
                MoreScreen(
                    api = api,
                    tabs = navConfig.moreTabs,
                    unread = nav.unread,
                    opens = AccountOpens(
                        tab = nav::openTab,
                        notifications = { nav.openActivity(ActivityTab.Notifications) },
                        activity = { nav.openActivity(ActivityTab.History) },
                        wanted = { nav.wantedTab.value = it; nav.openTab(Destination.Tab.Downloads) },
                        profile = { nav.navigate(Destination.Profile) },
                        signOut = onLogout,
                    ),
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun DetailContent(
    nav: NavigationState,
    api: KobblerApi,
    formFactor: FormFactor,
    player: dev.kobbler.kobplayer.Player?,
    gps: GlobalPlayerState,
    modifier: Modifier,
) {
    val playerScope = rememberCoroutineScope()
    when (val dest = nav.current) {
        is Destination.MovieDetail -> {
            val (state, retry) = rememberCached("movie-${dest.movieId}", dest.movieId) {
                api.getMovie(dest.movieId)
            }
            LowerShellOnFailure(gps, state, raised = dest.autoPlay)
            RefreshOnEvents(
                api = api,
                key = dest.movieId,
                matches = { (it.kind == "movie_updated" && it.idField("movie_id") == dest.movieId) || refreshesForProgress(it, dest.movieId) },
                onRefresh = retry,
            )
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { m ->
                InlineMoviePlayer(
                    movie = m,
                    api = api,
                    formFactor = formFactor,
                    player = player,
                    gps = gps,
                    autoPlay = dest.autoPlay,
                    onBack = { nav.goBack() },
                )
            }
        }
        is Destination.TvShowDetail -> {
            val cacheKey = if (dest.isEpisodeId) "show-via-ep-${dest.showId}" else "show-${dest.showId}"
            val (state, retry) = rememberCached(cacheKey, dest.showId, dest.isEpisodeId) {
                if (dest.isEpisodeId) api.getShow(api.getShowIdForEpisode(dest.showId))
                else api.getShow(dest.showId)
            }
            LowerShellOnFailure(gps, state, raised = dest.autoPlay)
            RefreshOnEvents(
                api = api,
                key = cacheKey,
                // Unfiltered by id, unlike the movie and book cases. This page is built
                // from show, season and episode rows; the season and episode events name
                // only themselves, and the show id is not even known here when the
                // screen was opened from an episode. The refresh is silent and coalesced,
                // so the cost of catching a neighbour's event is one request that
                // changes nothing on screen.
                matches = {
                    it.kind == "tv_show_updated" ||
                        it.kind == "tv_season_updated" ||
                        it.kind == "tv_episode_updated" ||
                        refreshesForProgress(it, (state as? Async.Ready)?.value?.id)
                },
                onRefresh = retry,
            )
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { fetched ->
                val s = remember(fetched, dest) { fetched.continuingFrom(dest.showId.takeIf { dest.isEpisodeId }) }
                InlineTvPlayer(
                    show = s,
                    api = api,
                    formFactor = formFactor,
                    player = player,
                    gps = gps,
                    autoPlay = dest.autoPlay,
                    initialSeasonId = dest.seasonId,
                    onBack = { nav.goBack() },
                    onEpisodeDetails = { nav.navigate(Destination.EpisodeDetail(it)) },
                )
            }
        }
        is Destination.EpisodeDetail -> {
            // Under the shows' prefix, so whatever makes a show stale makes this stale too.
            val cacheKey = "show-episode-${dest.episodeId}"
            val (state, retry) = rememberCached(cacheKey, dest.episodeId) { api.getEpisodePage(dest.episodeId) }
            RefreshOnEvents(
                api = api,
                key = cacheKey,
                matches = {
                    it.kind == "tv_show_updated" ||
                        it.kind == "tv_season_updated" ||
                        it.kind == "tv_episode_updated" ||
                        refreshesForProgress(it, (state as? Async.Ready)?.value?.show?.id)
                },
                onRefresh = retry,
            )
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { page ->
                InlineEpisodePlayer(
                    page = page,
                    api = api,
                    formFactor = formFactor,
                    player = player,
                    gps = gps,
                    onBack = { nav.goBack() },
                    onOpenShow = { nav.navigate(Destination.TvShowDetail(dest.episodeId, isEpisodeId = true)) },
                    onOpenEpisode = { nav.replace(dest, Destination.EpisodeDetail(it)) },
                )
            }
        }
        is Destination.BookDetail -> {
            val (state, retry) = rememberCached("book-${dest.bookId}", dest.bookId) { api.getBook(dest.bookId) }
            RefreshOnEvents(
                api = api,
                key = dest.bookId,
                matches = { it.kind == "library_updated" && it.idField("book_id") == dest.bookId },
                onRefresh = retry,
            )
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { book ->
                BookDetailScreen(
                    book = book,
                    api = api,
                    formFactor = formFactor,
                    onBack = { nav.goBack() },
                    onRead = { fromStart -> nav.navigate(Destination.BookReader(book.id, fromStart)) },
                    onListen = { fromStart -> nav.navigate(Destination.AudiobookPlayer(book.id, fromStart)) },
                    onViewComic = { nav.navigate(Destination.ComicViewer(book.id)) },
                    onAuthorClick = { authorId -> nav.navigate(Destination.AuthorDetail(authorId)) },
                    onSeriesClick = { seriesId -> nav.navigate(Destination.SeriesDetail(seriesId)) },
                    onBookClick = { nav.navigate(Destination.BookDetail(it)) },
                )
            }
        }
        is Destination.AuthorDetail -> {
            val (state, retry) = rememberCached("author-${dest.authorId}", dest.authorId) {
                coroutineScope {
                    val author = async { api.getAuthor(dest.authorId) }
                    val books = async { api.getAuthorBooks(dest.authorId) }
                    author.await() to books.await()
                }
            }
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { (author, books) ->
                AuthorDetailScreen(
                    author = author,
                    books = books,
                    formFactor = formFactor,
                    onBack = { nav.goBack() },
                    onBookClick = { book -> nav.navigate(Destination.BookDetail(book.id)) },
                    onSeriesClick = { seriesId -> nav.navigate(Destination.SeriesDetail(seriesId)) },
                )
            }
        }
        is Destination.SeriesDetail -> {
            val (state, retry) = rememberCached("series-${dest.seriesId}", dest.seriesId) {
                coroutineScope {
                    val series = async { api.getSeries(dest.seriesId) }
                    val books = async { api.getSeriesBooks(dest.seriesId) }
                    series.await() to books.await()
                }
            }
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { (series, books) ->
                SeriesDetailScreen(
                    series = series,
                    books = books,
                    formFactor = formFactor,
                    onBack = { nav.goBack() },
                    onBookClick = { book -> nav.navigate(Destination.BookDetail(book.id)) },
                    onAuthorClick = { authorId -> nav.navigate(Destination.AuthorDetail(authorId)) },
                )
            }
        }
        is Destination.DiscoverItemDetail -> {
            val (state, retry) = rememberCached(
                "discover-${dest.mediaType}-${dest.provider}-${dest.providerId}",
                dest.mediaType, dest.provider, dest.providerId,
            ) {
                api.getDiscoverDetail(dest.mediaType, dest.provider, dest.providerId)
            }
            // A For You pick can be refused from its page, where a remote can reach it; the
            // rail's long-press menu is touch-only.
            val forYou = remember(dest) {
                DataCache.get<HomeData>("home")?.forYou?.firstOrNull {
                    it.item.provider == dest.provider && it.item.providerId == dest.providerId
                }
            }
            val refuseScope = rememberCoroutineScope()
            val refusals = remember(forYou) {
                forYou?.let { entry ->
                    forYouRefusals(entry, api, refuseScope).map { it.copy(onClick = { it.onClick(); nav.goBack() }) }
                }.orEmpty()
            }
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { detail ->
                DiscoverDetailScreen(
                    refusals = refusals,
                    detail = detail,
                    api = api,
                    formFactor = formFactor,
                    player = player,
                    gps = gps,
                    onBack = { nav.goBack() },
                    onViewInLibrary = { mediaType, libraryId ->
                        libraryDestination(mediaType, libraryId)?.let { nav.replace(dest, it) }
                    },
                    onViewSeason = { showId, seasonId -> nav.replace(dest, Destination.TvShowDetail(showId, seasonId = seasonId)) },
                )
            }
        }
        is Destination.IptvChannelDetail -> {
            val (state, retry) = rememberCached("channel-${dest.channelId}", dest.channelId) {
                coroutineScope {
                    val channel = async { api.getIptvChannel(dest.channelId) }
                    val epg = async { api.getIptvChannelEpg(dest.channelId) }
                    val favourites = async { runCatching { api.getIptvFavourites() }.getOrDefault(emptySet()) }
                    channel.await().copy(isFavourite = dest.channelId in favourites.await()) to epg.await()
                }
            }
            AsyncContent(state, skeleton = { ChannelSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { (channel, epg) ->
                dev.kobbler.app.ui.detail.IptvChannelDetailScreen(
                    channel = channel,
                    epg = epg,
                    api = api,
                    player = player,
                    gps = gps,
                    onBack = { nav.goBack() },
                    formFactor = formFactor,
                )
            }
        }
        is Destination.LiveChannelDetail -> {
            val (state, retry) = rememberCached("live-channel-${dest.channelId}", dest.channelId) {
                coroutineScope {
                    // There is no GET /channels/{id}; guide/now is the one endpoint that
                    // returns a whole channel row for an id, so it doubles as the fallback
                    // for a channel the guide carries no entries for.
                    val guide = async { api.getLiveGuide(channelIds = listOf(dest.channelId)) }
                    val now = async { api.getLiveGuideNow(listOf(dest.channelId)).firstOrNull() }
                    val row = guide.await().firstOrNull { it.channel.id == dest.channelId }
                    val resolved = row?.channel ?: now.await()
                    requireNotNull(resolved) { "Channel not found" } to (row?.entries ?: emptyList())
                }
            }
            AsyncContent(state, skeleton = { ChannelSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { (channel, entries) ->
                dev.kobbler.app.ui.detail.LiveChannelDetailScreen(
                    channel = channel,
                    entries = entries,
                    api = api,
                    formFactor = formFactor,
                    onBack = { nav.goBack() },
                    onWatch = { ch -> dev.kobbler.app.ui.player.startLiveWatch(ch, player, gps, api, playerScope) },
                    onSeriesRule = if (api.canWant) { entry -> nav.navigate(Destination.LiveSeriesRuleDetail(null, entry.id)) } else null,
                )
            }
        }
        is Destination.LiveRecordingDetail -> {
            val (state, retry) = rememberCached("live-recording-${dest.recordingId}", dest.recordingId) {
                api.getLiveRecording(dest.recordingId)
            }
            AsyncContent(state, skeleton = { ChannelSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { recording ->
                dev.kobbler.app.ui.detail.LiveRecordingDetailScreen(
                    recording = recording,
                    api = api,
                    formFactor = formFactor,
                    onBack = { nav.goBack() },
                    onPlay = { rec -> dev.kobbler.app.ui.player.startRecordingPlayback(rec, player, gps, api, playerScope) },
                )
            }
        }
        is Destination.LiveSeriesRuleDetail -> {
            dev.kobbler.app.ui.dashboard.LiveSeriesRuleScreen(
                api = api,
                formFactor = formFactor,
                initialRuleId = dest.ruleId,
                seedGuideId = dest.seedGuideId,
                onBack = { nav.goBack() },
                modifier = modifier,
            )
        }
        is Destination.WatchHistory -> {
            dev.kobbler.app.ui.dashboard.WatchHistoryScreen(
                api = api,
                onBack = { nav.goBack() },
                modifier = modifier,
                formFactor = formFactor,
            )
        }
        is Destination.DiscoverList -> {
            DiscoverListScreen(
                browse = nav.discoverList,
                api = api,
                onBack = { nav.goBack() },
                onItemClick = { item -> nav.navigate(discoverItemDestination(item)) },
                modifier = modifier,
                formFactor = formFactor,
                menu = LocalAuthState.current.menu,
            )
        }
        is Destination.Menu -> {
            dev.kobbler.app.ui.dashboard.MenuScreen(
                onBack = { nav.goBack() },
                modifier = modifier,
                formFactor = formFactor,
            )
        }
        is Destination.HomeRows -> {
            dev.kobbler.app.ui.dashboard.HomeRowsScreen(
                api = api,
                onBack = { nav.goBack() },
                modifier = modifier,
                formFactor = formFactor,
            )
        }
        is Destination.Profile -> {
            dev.kobbler.app.ui.dashboard.ProfileScreen(
                api = api,
                onBack = { nav.goBack() },
                modifier = modifier,
                formFactor = formFactor,
            )
        }
        is Destination.PersonDetail -> {
            val (state, retry) = rememberCached("person-${dest.personId}", dest.personId) {
                coroutineScope {
                    val person = async { api.getPerson(dest.personId) }
                    val filmography = async { api.getPersonFilmography(dest.personId) }
                    person.await() to filmography.await()
                }
            }
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { (person, filmography) ->
                dev.kobbler.app.ui.detail.PersonDetailScreen(
                    person = person,
                    filmography = filmography,
                    api = api,
                    onBack = { nav.goBack() },
                    onCreditClick = { nav.navigate(creditDestination(it)) },
                    formFactor = formFactor,
                )
            }
        }
        is Destination.DiscoverPerson -> {
            val (state, retry) = rememberCached("person-tmdb-${dest.tmdbId}", dest.tmdbId) { api.getDiscoverPerson(dest.tmdbId) }
            AsyncContent(state, skeleton = { DetailSkeleton() }, onRetry = retry, onBack = { nav.goBack() }, modifier = modifier) { page ->
                LaunchedEffect(page.libraryId) { page.libraryId?.let { nav.replace(dest, Destination.PersonDetail(it)) } }
                if (page.libraryId == null) dev.kobbler.app.ui.detail.PersonDetailScreen(
                    person = page.person,
                    filmography = page.credits,
                    api = api,
                    onBack = { nav.goBack() },
                    onCreditClick = { nav.navigate(creditDestination(it)) },
                    formFactor = formFactor,
                )
            }
        }
        else -> {}
    }
}

// Desktop/TV pin their bar once, at the scaffold, rather than per tab.
@Composable
internal fun TabScreenWithTopBar(
    onBack: (() -> Unit)?,
    formFactor: FormFactor,
    content: @Composable () -> Unit,
) {
    if (formFactor != FormFactor.Phone) {
        Box(Modifier.fillMaxSize()) { content() }
        return
    }
    UnderTopBar(
        bar = { KobPhoneTopBar(onBack = onBack) },
        barHeight = phoneTopBarHeight(back = onBack != null),
    ) {
        CompositionLocalProvider(LocalPageCorner provides phonePageCorner(back = onBack != null), content = content)
    }
}

@Composable
private fun PlayerContent(
    nav: NavigationState,
    api: KobblerApi,
    formFactor: FormFactor,
    onToggleFullscreen: (() -> Unit)? = null,
    isFullscreen: Boolean = false,
) {
    when (val dest = nav.current) {
        is Destination.AudiobookPlayer -> {
            val (state, retry) = rememberCached("book-${dest.bookId}", dest.bookId) { api.getBook(dest.bookId) }
            AsyncContent(state, skeleton = { PlayerSkeleton() }, onRetry = retry, onBack = { nav.goBack() }) { book ->
                AudiobookPlayerScreen(
                    book = book,
                    api = api,
                    fromStart = dest.fromStart,
                    onBack = { nav.goBack() },
                    onOpenReader = { nav.navigate(Destination.BookReader(book.id)) },
                )
            }
        }
        is Destination.BookReader -> {
            val (state, retry) = rememberCached("book-${dest.bookId}", dest.bookId) { api.getBook(dest.bookId) }
            AsyncContent(state, skeleton = { ReaderSkeleton() }, onRetry = retry, onBack = { nav.goBack() }) { book ->
                ReaderScreen(
                    book = book,
                    api = api,
                    formFactor = formFactor,
                    onBack = { nav.goBack() },
                    fromStart = dest.fromStart,
                )
            }
        }
        is Destination.ComicViewer -> {
            val (state, retry) = rememberCached("book-${dest.bookId}", dest.bookId) { api.getBook(dest.bookId) }
            AsyncContent(state, skeleton = { ComicSkeleton() }, onRetry = retry, onBack = { nav.goBack() }) { book ->
                ComicReader(
                    book = book,
                    api = api,
                    onBack = { nav.goBack() },
                )
            }
        }
        else -> {}
    }
}
