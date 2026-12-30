package com.nuvio.app.features.livetv.ui.sports

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.nuvio.app.core.ui.LocalNuvioBottomNavigationOverlayPadding
import com.nuvio.app.core.ui.NuvioClassicNavigationBar
import com.nuvio.app.features.livetv.sports.SportsFollows
import com.nuvio.app.features.livetv.ui.MediaSectionTab
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_nav_search
import nuvio.composeapp.generated.resources.livetv_sports_following
import nuvio.composeapp.generated.resources.livetv_sports_my_sports
import nuvio.composeapp.generated.resources.livetv_sports_networks
import nuvio.composeapp.generated.resources.sports_section_games
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The places of the Sports section, in the order of its bottom row. */
internal enum class SportsPlace(val label: StringResource, val icon: ImageVector) {
    MINE(Res.string.livetv_sports_my_sports, Icons.Filled.SportsSoccer),
    GAMES(Res.string.sports_section_games, Icons.Filled.CalendarMonth),
    SEARCH(Res.string.compose_nav_search, Icons.Filled.Search),
    FOLLOWING(Res.string.livetv_sports_following, Icons.Filled.Star),
    NETWORKS(Res.string.livetv_sports_networks, Icons.Filled.LiveTv),
}

/** Which place of Sports is open; the bottom row picks it and the page shows it. */
internal object SportsPlaces {
    private var picked by mutableStateOf<SportsPlace?>(null)

    /** Goes up when the open place is touched again: its page goes back to the top. */
    var taps by mutableIntStateOf(0)
        private set

    /** Where Sports opens: your own teams, or every game while you follow nothing. */
    fun home(follows: SportsFollows): SportsPlace = if (follows.isEmpty) SportsPlace.GAMES else SportsPlace.MINE

    fun now(follows: SportsFollows): SportsPlace = picked ?: home(follows)

    fun pick(place: SportsPlace, follows: SportsFollows) {
        if (place == now(follows)) taps++
        picked = place
    }

    fun reset() { picked = null }
}

/** True while the app's own bar shows the places of Sports; else the page has a row of its own. */
internal val LocalSportsPlacesInBar = compositionLocalOf { false }

@Composable
internal fun sportsSectionTabs(follows: SportsFollows): List<MediaSectionTab> {
    val now = SportsPlaces.now(follows)
    return SportsPlace.entries.map { MediaSectionTab(it.name, stringResource(it.label), it.icon, it == now) }
}

/** The bottom row of Sports opened as a page of its own, or above a phone's own tab bar. */
@Composable
internal fun SportsPlacesRow(tabs: List<MediaSectionTab>, onPick: (SportsPlace) -> Unit) {
    NuvioClassicNavigationBar(
        modifier = Modifier.padding(bottom = LocalNuvioBottomNavigationOverlayPadding.current),
        itemCount = tabs.size,
    ) {
        tabs.forEach { tab ->
            NavItem(selected = tab.selected, onClick = { onPick(SportsPlace.valueOf(tab.id)) }, icon = tab.icon, contentDescription = tab.label)
        }
    }
}
