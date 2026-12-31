package com.nuvio.app.features.livetv.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.ticket.HomePage
import com.nuvio.app.features.livetv.model.LiveTvSettings
import com.nuvio.app.features.livetv.ondemand.VodKind

/** Adds IPTV sections around the host's existing catalog block, without replacing its search. */
internal fun LazyListScope.liveTvSearchSections(query: String, settings: LiveTvSettings, beforeCatalog: Boolean, page: HomePage = HomePage.All, none: (@Composable () -> Unit)? = null) {
    val sources = liveTvSearchSources(settings, LiveTvSearchOrigin.GLOBAL)
    val catalog = sources.indexOf(LiveTvSearchSource.CATALOG).takeIf { it >= 0 } ?: sources.size
    sources.forEachIndexed { index, source ->
        if ((index < catalog) == beforeCatalog) when (source) {
            LiveTvSearchSource.LIVE -> if (page == HomePage.All || page == HomePage.Live) item(key = "live_tv_search_row") {
                LiveTvSearchRow(query = query, modifier = Modifier.padding(bottom = 12.dp), none = none)
            }
            LiveTvSearchSource.ON_DEMAND -> when (page) {
                HomePage.All -> listOf(VodKind.MOVIE, VodKind.SERIES)
                HomePage.Movies -> listOf(VodKind.MOVIE)
                HomePage.Series -> listOf(VodKind.SERIES)
                HomePage.Anime, HomePage.Live -> null
            }?.let { kinds -> item(key = "on_demand_search_rows") { OnDemandSearchRows(query = query, kinds = kinds) } }
            LiveTvSearchSource.CATALOG -> Unit
        }
    }
}
