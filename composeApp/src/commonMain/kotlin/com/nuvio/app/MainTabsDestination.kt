package com.nuvio.app

import com.nuvio.app.core.ui.TicketThemed
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.core.ui.NuvioDockedBar
import com.nuvio.app.core.ui.HomeTicketColors
import com.nuvio.app.core.ui.DockedBarCorner
import com.nuvio.app.core.ui.LocalTicketLook
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalNuvioBottomNavigationOverlayPadding
import com.nuvio.app.core.ui.LocalNuvioNavBarScrollState
import com.nuvio.app.core.ui.NuvioNavBarScrollState
import com.nuvio.app.core.ui.NuvioClassicNavigationBar
import com.nuvio.app.core.ui.FloatingNavigationBar
import com.nuvio.app.core.ui.FloatingNavigationItem
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.nuvioBottomNavigationBarInsets
import com.nuvio.app.core.ui.rememberNuvioNavBarScrollState
import com.nuvio.app.features.livetv.data.LiveTvPreferences
import com.nuvio.app.features.livetv.ui.MediaPages
import com.nuvio.app.features.livetv.ui.MediaPagesInline
import com.nuvio.app.features.livetv.sports.SportsRepository
import com.nuvio.app.features.livetv.ui.sports.LocalSportsPlacesInBar
import com.nuvio.app.features.livetv.ui.sports.SportsPlace
import com.nuvio.app.features.livetv.ui.sports.SportsPlaces
import com.nuvio.app.features.livetv.ui.sports.sportsSectionTabs
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileSwitcherTab
import com.nuvio.app.features.settings.NavBarStyle
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.tv.TvMode
import com.nuvio.app.tv.TvRail
import com.nuvio.app.tv.TvRailWidth
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_nav_home
import nuvio.composeapp.generated.resources.compose_nav_library
import nuvio.composeapp.generated.resources.compose_nav_profile
import nuvio.composeapp.generated.resources.compose_nav_search
import nuvio.composeapp.generated.resources.livetv_title
import nuvio.composeapp.generated.resources.livetv_sports
import nuvio.composeapp.generated.resources.sidebar_library
import nuvio.composeapp.generated.resources.sidebar_search
import nuvio.composeapp.generated.resources.phone_menu_more
import nuvio.composeapp.generated.resources.tv_close_video
import nuvio.composeapp.generated.resources.tv_stop_music
import org.jetbrains.compose.resources.stringResource

// On a phone, rotating for full screen can cross the tablet breakpoint. Switching between
// the inline page and the dialog disposes the player, so keep its host until NuTube closes.
@Composable
internal fun rememberTabLayout(wide: Boolean, keepNuTubeHost: Boolean): Boolean =
    if (keepNuTubeHost) remember { wide } else wide

@Composable
internal fun MainTabsDestination(
    selectedTab: AppScreenTab,
    initialHomeReady: Boolean,
    rootRouteActive: Boolean,
    useTabletFloatingTabBar: Boolean,
    useNativeNavigation: Boolean,
    useNativeTabBar: Boolean,
    liquidGlassNativeTabBarSupported: Boolean,
    liquidGlassNativeTabBarEnabled: Boolean,
    requests: AppTabRequests,
    state: AppTabState,
    actions: (isTabletLayout: Boolean) -> AppTabActions,
    onBack: () -> Unit,
    onTabSelected: (AppScreenTab) -> Unit,
    onProfileSelected: (NuvioProfile) -> Unit,
    onAddProfileRequested: () -> Unit,
) {
    PlatformBackHandler(enabled = rootRouteActive, onBack = onBack)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useMenu = PhoneMenu.supported && !useNativeNavigation
        val mediaShowing by MediaPages.showing.collectAsStateWithLifecycle()
        val isTabletLayout = rememberTabLayout(
            // A TV keeps the phone's pages, with the menu at the side.
            wide = !TvMode.on && (useTabletFloatingTabBar || maxWidth >= 768.dp),
            keepNuTubeHost = useMenu && mediaShowing == MediaPages.VIDEOS,
        )
        val tabActions = remember(actions, isTabletLayout) { actions(isTabletLayout) }
        val useNativeBottomTabs = if (useNativeNavigation) {
            useNativeTabBar
        } else {
            liquidGlassNativeTabBarSupported && liquidGlassNativeTabBarEnabled && initialHomeReady
        }
        val tabsRouteActive = rootRouteActive
        val navBarScrollState = rememberNuvioNavBarScrollState()
        val navBarHazeState = rememberHazeState()
        val chosenNavBarStyle by remember { ThemeSettingsRepository.navBarStyle }.collectAsStateWithLifecycle()
        // The ticket look has one bar of its own, fixed at the bottom like the classic one.
        val tv = TvMode.on
        val docked = LocalTicketLook.current && !isTabletLayout && !useNativeBottomTabs && !tv
        val navBarStyleSetting = if (docked || tv) NavBarStyle.CLASSIC else chosenNavBarStyle
        val navBarGlowEnabled by ThemeSettingsRepository.navBarGlowEnabled.collectAsStateWithLifecycle()
        val liveTvSettings by remember { LiveTvPreferences.settings }.collectAsStateWithLifecycle()
        val showLiveTvTab = liveTvSettings.showInSidebar
        val liveTvLabel = stringResource(Res.string.livetv_title)
        val sportsSettings by remember { SportsRepository.settings }.collectAsStateWithLifecycle()
        val showSportsTab = sportsSettings.showInSidebar && !useNativeNavigation
        val sportsLabel = stringResource(Res.string.livetv_sports)
        // Settings › Menu & Features: the pages the person put in the bar, then More for the rest.
        // iPhone's own (native) tab bar keeps the fixed tabs below.
        LaunchedEffect(useMenu) { PhoneMenu.setInUse(useMenu) }
        val menuLayout by remember { PhoneMenu.layout }.collectAsStateWithLifecycle(PhoneMenu.current())
        val visiblePages = rememberVisibleMenuPages()
        val barPages = PhoneMenu.barPages(menuLayout, visiblePages)
        val showMore = PhoneMenu.morePages(menuLayout, visiblePages).isNotEmpty()
        val pageLabels = MenuPage.entries.associateWith { it.label() }
        val moreLabel = stringResource(Res.string.phone_menu_more)
        val profileLabel = stringResource(Res.string.compose_nav_profile)
        val selectedMenuPage = MenuPage.ofTab(selectedTab)
        val moreSelected = selectedTab == AppScreenTab.More ||
            (useMenu && selectedMenuPage != null && selectedMenuPage !in barPages)
        // NuTube and Music show as pages above the menu bar: their item is the lit one while they're open.
        fun pageSelected(page: MenuPage) = when {
            page == MenuPage.NuTube -> mediaShowing == MediaPages.VIDEOS
            page == MenuPage.Music -> mediaShowing == MediaPages.MUSIC
            mediaShowing != null -> false
            else -> page.tab != null && page.tab == selectedTab
        }
        fun openPage(page: MenuPage) {
            val tab = page.tab
            // Any other page leaves NuTube or Music.
            if (page != MenuPage.NuTube && page != MenuPage.Music) MediaPages.close()
            if (tab != null) onTabSelected(tab) else tabActions.onOpenMenuPage(page)
        }
        val availableTab = when {
            selectedTab == AppScreenTab.More && (!useMenu || !showMore) -> AppScreenTab.Home
            useMenu && selectedMenuPage in menuLayout.hidden -> AppScreenTab.Home
            useMenu && selectedTab == AppScreenTab.LiveTv && !showLiveTvTab -> AppScreenTab.Home
            else -> sportsNavigationFallback(selectedTab, showSportsTab, showLiveTvTab)
        }
        LaunchedEffect(rootRouteActive, selectedTab, availableTab) {
            if (rootRouteActive && availableTab != selectedTab) onTabSelected(availableTab)
        }
        val menuItems = barPages.map { page ->
            if (page == MenuPage.Settings) {
                FloatingNavigationItem(
                    selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                    onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Settings) },
                    label = profileLabel,
                    content = { onClick ->
                        ProfileSwitcherTab(
                            selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                            onClick = onClick,
                            onProfileSelected = onProfileSelected,
                            onAddProfileRequested = onAddProfileRequested,
                            hazeState = navBarHazeState,
                            popupBelowAnchor = isTabletLayout,
                        )
                    },
                )
            } else {
                FloatingNavigationItem(
                    selected = pageSelected(page),
                    onClick = { openPage(page) },
                    icon = if (page.drawable == null) page.vector else null,
                    drawable = page.drawable,
                    label = pageLabels.getValue(page),
                )
            }
        } + listOfNotNull(
            if (showMore) FloatingNavigationItem(
                selected = mediaShowing == null && moreSelected,
                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.More) },
                icon = MoreTabIcon,
                label = moreLabel,
            ) else null,
        )
        val legacyNavigationItems = listOfNotNull(
            FloatingNavigationItem(
                selected = mediaShowing == null && selectedTab == AppScreenTab.Home,
                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Home) },
                icon = Icons.Filled.Home,
                label = stringResource(Res.string.compose_nav_home),
            ),
            FloatingNavigationItem(
                selected = mediaShowing == null && selectedTab == AppScreenTab.Search,
                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Search) },
                drawable = Res.drawable.sidebar_search,
                label = stringResource(Res.string.compose_nav_search),
            ),
            FloatingNavigationItem(
                selected = mediaShowing == null && selectedTab == AppScreenTab.Library,
                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Library) },
                drawable = Res.drawable.sidebar_library,
                label = stringResource(Res.string.compose_nav_library),
            ),
            if (showLiveTvTab) FloatingNavigationItem(
                selected = mediaShowing == null && selectedTab == AppScreenTab.LiveTv,
                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.LiveTv) },
                icon = Icons.Filled.LiveTv,
                label = liveTvLabel,
            ) else null,
            if (showSportsTab) FloatingNavigationItem(
                selected = mediaShowing == null && selectedTab == AppScreenTab.Sports,
                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Sports) },
                icon = Icons.Filled.SportsSoccer,
                label = sportsLabel,
            ) else null,
            FloatingNavigationItem(
                selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Settings) },
                label = stringResource(Res.string.compose_nav_profile),
                content = { onClick ->
                    ProfileSwitcherTab(
                        selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                        onClick = onClick,
                        onProfileSelected = onProfileSelected,
                        onAddProfileRequested = onAddProfileRequested,
                        hazeState = navBarHazeState,
                        popupBelowAnchor = isTabletLayout,
                    )
                },
            ),
        )
        // Free-Tube, Music and Sports are sections of their own: while one is open, the bar shows its places.
        val sportsOpen = selectedTab == AppScreenTab.Sports && availableTab == AppScreenTab.Sports
        val sportsFollows by remember { SportsRepository.follows }.collectAsStateWithLifecycle()
        val section = when {
            MediaPages.hostedInline -> MediaPages.section
            sportsOpen -> sportsSectionTabs(sportsFollows)
            else -> emptyList()
        }
        fun pickSection(id: String) {
            if (MediaPages.hostedInline) MediaPages.pickSection(id) else SportsPlaces.pick(SportsPlace.valueOf(id), sportsFollows)
        }
        LaunchedEffect(section.isEmpty(), navBarStyleSetting) {
            if (section.isNotEmpty() && navBarStyleSetting == NavBarStyle.ADAPTIVE) navBarScrollState.expand()
        }
        val floatingNavigationItems = when {
            section.isNotEmpty() -> section.map { tab ->
                FloatingNavigationItem(selected = tab.selected, onClick = { pickSection(tab.id) }, icon = tab.icon, label = tab.label)
            }
            useMenu -> menuItems
            else -> legacyNavigationItems
        }
        // The music bar above the menu bar (while a song is loaded): pages leave room for it.
        var musicBarShown by remember { mutableStateOf(false) }
        val musicBarRoom = if (musicBarShown) MusicBarRoom else 0.dp

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = if (tv) TvRailWidth else 0.dp)
                .alpha(if (initialHomeReady) 1f else 0f),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (tv) {
                    // The menu is at the side.
                } else if (docked) {
                    val onHome = selectedTab == AppScreenTab.Home && mediaShowing == null && section.isEmpty()
                    val player = MediaPages.musicBar
                    val sectionBar = MediaPages.sectionBar
                    if (sectionBar != null && MediaPages.hostedInline && section.isNotEmpty()) {
                        sectionBar(mediaShowing == MediaPages.VIDEOS, MediaPages.section, ::pickSection, nuvioBottomNavigationBarInsets().asPaddingValues()) {
                            if (player != null && rootRouteActive) player(Modifier, true)
                        }
                    } else TicketThemed(if (onHome) HomeTicketColors.palette else TicketPalette.Amber) {
                        NuvioDockedBar(floatingNavigationItems) { if (player != null && rootRouteActive) player(Modifier, true) }
                    }
                } else if (!isTabletLayout && !useNativeBottomTabs && navBarStyleSetting == NavBarStyle.CLASSIC && section.isNotEmpty()) {
                    NuvioClassicNavigationBar(itemCount = section.size) {
                        section.forEach { tab ->
                            NavItem(selected = tab.selected, onClick = { pickSection(tab.id) }, icon = tab.icon, contentDescription = tab.label)
                        }
                    }
                } else if (!isTabletLayout && !useNativeBottomTabs && navBarStyleSetting == NavBarStyle.CLASSIC && useMenu) {
                    NuvioClassicNavigationBar(itemCount = floatingNavigationItems.size) {
                        barPages.forEach { page ->
                            val drawable = page.drawable
                            when {
                                page == MenuPage.Settings -> NavItem(
                                    selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                                    onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Settings) },
                                ) {
                                    ProfileSwitcherTab(
                                        selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                                        onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Settings) },
                                        onProfileSelected = onProfileSelected,
                                        onAddProfileRequested = onAddProfileRequested,
                                    )
                                }
                                drawable != null -> NavItem(
                                    selected = pageSelected(page),
                                    onClick = { openPage(page) },
                                    icon = drawable,
                                    contentDescription = pageLabels.getValue(page),
                                )
                                else -> NavItem(
                                    selected = pageSelected(page),
                                    onClick = { openPage(page) },
                                    icon = page.vector,
                                    contentDescription = pageLabels.getValue(page),
                                )
                            }
                        }
                        if (showMore) {
                            NavItem(
                                selected = mediaShowing == null && moreSelected,
                                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.More) },
                                icon = MoreTabIcon,
                                contentDescription = moreLabel,
                            )
                        }
                    }
                } else if (!isTabletLayout && !useNativeBottomTabs && navBarStyleSetting == NavBarStyle.CLASSIC) {
                    NuvioClassicNavigationBar(itemCount = floatingNavigationItems.size) {
                        NavItem(
                            selected = mediaShowing == null && selectedTab == AppScreenTab.Home,
                            onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Home) },
                            icon = Icons.Filled.Home,
                            contentDescription = stringResource(Res.string.compose_nav_home),
                        )
                        NavItem(
                            selected = mediaShowing == null && selectedTab == AppScreenTab.Search,
                            onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Search) },
                            icon = Res.drawable.sidebar_search,
                            contentDescription = stringResource(Res.string.compose_nav_search),
                        )
                        NavItem(
                            selected = mediaShowing == null && selectedTab == AppScreenTab.Library,
                            onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Library) },
                            icon = Res.drawable.sidebar_library,
                            contentDescription = stringResource(Res.string.compose_nav_library),
                        )
                        if (showLiveTvTab) {
                            NavItem(
                                selected = mediaShowing == null && selectedTab == AppScreenTab.LiveTv,
                                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.LiveTv) },
                                icon = Icons.Filled.LiveTv,
                                contentDescription = liveTvLabel,
                            )
                        }
                        if (showSportsTab) {
                            NavItem(
                                selected = mediaShowing == null && selectedTab == AppScreenTab.Sports,
                                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Sports) },
                                icon = Icons.Filled.SportsSoccer,
                                contentDescription = sportsLabel,
                            )
                        }
                        NavItem(
                            selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                            onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Settings) },
                        ) {
                            ProfileSwitcherTab(
                                selected = mediaShowing == null && selectedTab == AppScreenTab.Settings,
                                onClick = { MediaPages.close(); onTabSelected(AppScreenTab.Settings) },
                                onProfileSelected = onProfileSelected,
                                onAddProfileRequested = onAddProfileRequested,
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                // Pages run on under the round corners of the docked bar, and scroll that much further.
                val pagePadding = if (docked) PaddingValues(bottom = (innerPadding.calculateBottomPadding() - DockedBarCorner).coerceAtLeast(0.dp)) else innerPadding
                val underCorners = if (docked) (DockedBarCorner - WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()).coerceAtLeast(0.dp) else 0.dp
                CompositionLocalProvider(
                    LocalNuvioBottomNavigationOverlayPadding provides (if (useNativeBottomTabs) 49.dp else if (!isTabletLayout && navBarStyleSetting != NavBarStyle.CLASSIC) 72.dp else 0.dp) + musicBarRoom + underCorners,
                    LocalNuvioNavBarScrollState provides navBarScrollState,
                    LocalSportsPlacesInBar provides !useNativeBottomTabs,
                ) {
                    AppTabHost(
                        selectedTab = selectedTab,
                        requests = requests,
                        state = state,
                        actions = tabActions,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(when {
                                MediaPages.hostedInline -> Modifier.clearAndSetSemantics {}
                                // On a TV nothing looks through to the page.
                                TvMode.on -> Modifier
                                isTabletLayout || navBarStyleSetting != NavBarStyle.CLASSIC -> Modifier.hazeSource(state = navBarHazeState)
                                else -> Modifier
                            })
                            .then(if (navBarStyleSetting == NavBarStyle.ADAPTIVE) Modifier.nestedScroll(navBarScrollState.nestedScrollConnection) else Modifier)
                            .padding(pagePadding),
                    )
                }

                // NuTube or Music opened from the menu bar (or a menu-bar page): a page here, under the bar.
                if (useMenu && !isTabletLayout && !useNativeBottomTabs && rootRouteActive) {
                    val barRoom = if (navBarStyleSetting != NavBarStyle.CLASSIC) {
                        72.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    } else 0.dp
                    MediaPagesInline(Modifier.fillMaxSize().padding(innerPadding).padding(bottom = barRoom + musicBarRoom))
                }

                // Music playing: its bar sits just above the menu bar on every page.
                val musicBar = MediaPages.musicBar
                if (musicBar != null && rootRouteActive && !useNativeBottomTabs && !docked) {
                    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val above = when {
                        isTabletLayout -> navBottom + 8.dp
                        navBarStyleSetting != NavBarStyle.CLASSIC -> navBottom + 72.dp
                        else -> innerPadding.calculateBottomPadding() + 6.dp
                    }
                    val shown = musicBar(
                        Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().padding(bottom = above),
                        false,
                    )
                    SideEffect { musicBarShown = shown }
                } else {
                    SideEffect { musicBarShown = false }
                }

                if (isTabletLayout && !useNativeBottomTabs) {
                    val tabletNavBarScrollState = remember { NuvioNavBarScrollState().apply { collapse() } }
                    FloatingNavigationBar(
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 416.dp),
                        scrollState = tabletNavBarScrollState,
                        hazeState = navBarHazeState,
                        contentPadding = PaddingValues(
                            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp,
                            bottom = 8.dp,
                        ),
                        compactSize = true,
                        items = floatingNavigationItems,
                        glowEnabled = navBarGlowEnabled,
                    )
                }

                if (!isTabletLayout && !useNativeBottomTabs && navBarStyleSetting != NavBarStyle.CLASSIC) {
                    when (navBarStyleSetting) {
                        NavBarStyle.EXPANDED -> navBarScrollState.expand()
                        NavBarStyle.COMPACT -> navBarScrollState.collapse()
                        else -> {}
                    }
                    FloatingNavigationBar(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        scrollState = navBarScrollState,
                        hazeState = if (MediaPages.hostedInline) null else navBarHazeState,
                        items = floatingNavigationItems,
                        glowEnabled = navBarGlowEnabled,
                    )
                }
            }
        }

        if (tv && initialHomeReady) {
            fun railItem(page: MenuPage) = FloatingNavigationItem(
                selected = if (page == MenuPage.Settings) mediaShowing == null && selectedTab == AppScreenTab.Settings else pageSelected(page),
                onClick = { if (page == MenuPage.Settings) { MediaPages.close(); onTabSelected(AppScreenTab.Settings) } else openPage(page) },
                icon = if (page.drawable == null) page.vector else null,
                drawable = page.drawable,
                label = pageLabels.getValue(page),
            )
            TvRail(
                items = (barPages + PhoneMenu.morePages(menuLayout, visiblePages)).distinct().sortedBy { it == MenuPage.Settings }.map(::railItem),
                section = section.map { tab -> FloatingNavigationItem(selected = tab.selected, onClick = { pickSection(tab.id) }, icon = tab.icon, label = tab.label) },
                modifier = Modifier.align(Alignment.CenterStart),
                playing = buildList {
                    if (musicBarShown) add(FloatingNavigationItem(selected = false, onClick = { MediaPages.stopMusic() }, icon = Icons.Filled.Close, label = stringResource(Res.string.tv_stop_music)))
                    if (com.nuvio.app.features.player.MiniPlayer.session != null) add(FloatingNavigationItem(selected = false, onClick = com.nuvio.app.features.player.MiniPlayer::close, icon = Icons.Filled.Close, label = stringResource(Res.string.tv_close_video)))
                },
            )
        }
    }
}

/** Height the music bar takes above the menu bar, left free at the bottom of pages. */
private val MusicBarRoom = 66.dp
