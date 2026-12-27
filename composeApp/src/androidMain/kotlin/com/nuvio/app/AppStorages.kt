package com.nuvio.app

import android.content.Context
import com.nuvio.app.core.auth.AuthStorage
import com.nuvio.app.core.network.ServerConfigurationStorage
import com.nuvio.app.core.poster.CustomPosterUrlStorage
import com.nuvio.app.core.sync.SyncClientIdentityStorage
import com.nuvio.app.core.ui.CardDepthStyleStorage
import com.nuvio.app.core.ui.PosterCardStyleStorage
import com.nuvio.app.features.addons.AddonHttpClientProvider
import com.nuvio.app.features.addons.AddonStorage
import com.nuvio.app.features.calendar.CalendarStorage
import com.nuvio.app.features.collection.CollectionMobileSettingsStorage
import com.nuvio.app.features.collection.CollectionStorage
import com.nuvio.app.features.debrid.DebridSettingsStorage
import com.nuvio.app.features.details.MetaScreenSettingsStorage
import com.nuvio.app.features.details.SeasonViewModeStorage
import com.nuvio.app.features.downloads.DownloadsLiveStatusPlatform
import com.nuvio.app.features.downloads.DownloadsPlatformDownloader
import com.nuvio.app.features.downloads.DownloadsStorage
import com.nuvio.app.features.home.HomeCatalogSettingsStorage
import com.nuvio.app.features.library.LibraryDisplaySettingsStorage
import com.nuvio.app.features.library.LibraryStorage
import com.nuvio.app.features.livetv.LiveTvPreferencesAndroid
import com.nuvio.app.features.mdblist.MdbListSettingsStorage
import com.nuvio.app.features.mdblist.PlatformMdbListAuthPersistence
import com.nuvio.app.features.mdblist.PlatformMdbListSyncStorage
import com.nuvio.app.features.membership.MemberAssetStorage
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsStorage
import com.nuvio.app.features.p2p.P2pSettingsStorage
import com.nuvio.app.features.p2p.P2pStreamingEngine
import com.nuvio.app.features.player.ExternalPlayerPlatform
import com.nuvio.app.features.player.PlayerSettingsStorage
import com.nuvio.app.features.player.PlayerTrackPreferenceStorage
import com.nuvio.app.features.player.SubtitleFileCache
import com.nuvio.app.features.plugins.PluginStorage
import com.nuvio.app.features.profiles.AvatarStorage
import com.nuvio.app.features.profiles.ProfilePinCacheStorage
import com.nuvio.app.features.profiles.ProfileStorage
import com.nuvio.app.features.search.DiscoverSelectionStorage
import com.nuvio.app.features.search.SearchHistoryStorage
import com.nuvio.app.features.servers.ServerStorage
import com.nuvio.app.features.settings.ThemeSettingsStorage
import com.nuvio.app.features.simkl.SimklAuthStorage
import com.nuvio.app.features.simkl.SimklSyncStorage
import com.nuvio.app.features.streams.BingeGroupCacheStorage
import com.nuvio.app.features.streams.StreamBadgeSettingsStorage
import com.nuvio.app.features.streams.StreamLinkCacheStorage
import com.nuvio.app.features.streams.StreamNetworkRecovery
import com.nuvio.app.features.tmdb.TmdbSettingsStorage
import com.nuvio.app.features.trakt.TraktAuthStorage
import com.nuvio.app.features.trakt.TraktCommentsStorage
import com.nuvio.app.features.trakt.TraktLibraryStorage
import com.nuvio.app.features.trakt.TraktSettingsStorage
import com.nuvio.app.features.trakt.TraktSyncStorage
import com.nuvio.app.features.usenet.UsenetPlatform
import com.nuvio.app.features.watched.WatchedStorage
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentStorage
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesStorage
import com.nuvio.app.features.watchprogress.ResumePromptStorage
import com.nuvio.app.features.watchprogress.WatchProgressStorage

/** Where the app's settings and lists are kept. Needed before any repository is used. */
internal object AppStorages {
    fun initialize(app: Context) {
        SyncClientIdentityStorage.initialize(app)
        AddonHttpClientProvider.initialize(app)
        AddonStorage.initialize(app)
        AuthStorage.initialize(app)
        LibraryStorage.initialize(app)
        WatchedStorage.initialize(app)
        MetaScreenSettingsStorage.initialize(app)
        com.nuvio.app.features.shuffle.EpisodeShuffleStorage.initialize(app)
        HomeCatalogSettingsStorage.initialize(app)
        PlayerSettingsStorage.initialize(app)
        PlayerTrackPreferenceStorage.initialize(app)
        P2pSettingsStorage.initialize(app)
        P2pStreamingEngine.initialize(app)
        UsenetPlatform.initialize(app)
        ExternalPlayerPlatform.initialize(app)
        SubtitleFileCache.initialize(app)
        ProfileStorage.initialize(app)
        AvatarStorage.initialize(app)
        ProfilePinCacheStorage.initialize(app)
        MemberAssetStorage.initialize(app)
        DiscoverSelectionStorage.initialize(app)
        SearchHistoryStorage.initialize(app)
        com.nuvio.app.features.torrentsearch.TorrentSearchStorage.initialize(app)
        com.nuvio.app.features.curio.CurioStorage.initialize(app)
        SeasonViewModeStorage.initialize(app)
        PosterCardStyleStorage.initialize(app)
        CustomPosterUrlStorage.initialize(app)
        CardDepthStyleStorage.initialize(app)
        DebridSettingsStorage.initialize(app)
        TmdbSettingsStorage.initialize(app)
        MdbListSettingsStorage.initialize(app)
        TraktAuthStorage.initialize(app)
        TraktCommentsStorage.initialize(app)
        TraktLibraryStorage.initialize(app)
        TraktSettingsStorage.initialize(app)
        TraktSyncStorage.initialize(app)
        PlatformMdbListAuthPersistence.initialize(app)
        ServerStorage.initialize(app)
        PlatformMdbListSyncStorage.initialize(app)
        SimklAuthStorage.initialize(app)
        SimklSyncStorage.initialize(app)
        LibraryDisplaySettingsStorage.initialize(app)
        ContinueWatchingPreferencesStorage.initialize(app)
        ResumePromptStorage.initialize(app)
        ContinueWatchingEnrichmentStorage.initialize(app)
        EpisodeReleaseNotificationsStorage.initialize(app)
        CalendarStorage.initialize(app)
        WatchProgressStorage.initialize(app)
        StreamLinkCacheStorage.initialize(app)
        StreamBadgeSettingsStorage.initialize(app)
        BingeGroupCacheStorage.initialize(app)
        PluginStorage.initialize(app)
        CollectionMobileSettingsStorage.initialize(app)
        CollectionStorage.initialize(app)
        DownloadsStorage.initialize(app)
        DownloadsPlatformDownloader.initialize(app)
        DownloadsLiveStatusPlatform.initialize(app)
    }

    /** What MainActivity prepares, for work that needs the repositories while no screen was opened. */
    fun initializeForBackground(app: Context) {
        ThemeSettingsStorage.initialize(app)
        StreamNetworkRecovery.initialize(app)
        // Before Live TV: it reads the active server, which must see a saved custom server.
        ServerConfigurationStorage.initialize(app)
        LiveTvPreferencesAndroid.initialize(app)
        initialize(app)
    }
}
