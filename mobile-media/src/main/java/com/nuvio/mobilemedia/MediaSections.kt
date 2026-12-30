/* SPDX-License-Identifier: GPL-3.0-only */
package com.nuvio.mobilemedia

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.mobilemedia.music.MusicTab
import com.nuvio.mobilemedia.youtube.YtTab

/** One button of the row at the bottom of Free-Tube or Music. The app draws it in place of its own menu bar. */
data class SectionTab(val id: String, val label: String, val icon: ImageVector, val selected: Boolean)

/** The places of Free-Tube's bottom row; the feeds of YouTube are spread over them. */
internal enum class TubeSection(val feeds: List<YtTab>) {
    HOME(listOf(YtTab.HOME, YtTab.LIVE, YtTab.MUSIC, YtTab.GAMING, YtTab.NEWS, YtTab.SPORTS)),
    SHORTS(listOf(YtTab.SHORTS)),
    SEARCH(emptyList()),
    SUBSCRIPTIONS(listOf(YtTab.SUBSCRIPTIONS)),
    LIBRARY(listOf(YtTab.HISTORY, YtTab.PLAYLISTS)),
}

/** Feeds switched off in Settings leave their place empty. Search and Library (with the saved videos) always stay. */
internal fun tubeSections(shown: List<YtTab>): List<TubeSection> =
    TubeSection.entries.filter { section -> section == TubeSection.SEARCH || section == TubeSection.LIBRARY || section.feeds.any { it in shown } }

/** The feed a place opens on: its own first one, or else the first that is switched on. */
internal fun TubeSection.opensOn(shown: List<YtTab>): YtTab? = feeds.firstOrNull { it in shown }

internal fun sectionOf(feed: YtTab): TubeSection = TubeSection.entries.first { feed in it.feeds }

@Composable
internal fun tubeTabs(shown: List<YtTab>, now: TubeSection): List<SectionTab> = tubeSections(shown).map { section ->
    val (label, icon) = when (section) {
        TubeSection.HOME -> R.string.nutube_tab_home to Icons.Default.Home
        TubeSection.SHORTS -> R.string.nutube_tab_shorts to Icons.Default.Bolt
        TubeSection.SEARCH -> R.string.media_search to Icons.Default.Search
        TubeSection.SUBSCRIPTIONS -> R.string.nutube_tab_subscriptions to Icons.Default.Subscriptions
        TubeSection.LIBRARY -> R.string.music_tab_library to Icons.Default.VideoLibrary
    }
    SectionTab(section.name, stringResource(label), icon, section == now)
}

@Composable
internal fun musicTabs(now: MusicTab): List<SectionTab> =
    listOf(MusicTab.HOME to Icons.Default.Home, MusicTab.EXPLORE to Icons.Default.Explore, MusicTab.SEARCH to Icons.Default.Search,
        MusicTab.LIBRARY to Icons.Default.LibraryMusic, MusicTab.LOCAL to Icons.Default.Smartphone)
        .map { (tab, icon) -> SectionTab(tab.name, stringResource(tab.titleRes), icon, tab == now) }

/** The bottom row where the app's menu bar isn't there to draw it: the page opened over another page. */
@Composable
internal fun SectionRow(tabs: List<SectionTab>, pick: (String) -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        tabs.forEach { tab ->
            val color = if (tab.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).semantics { selected = tab.selected }
                    .clickable(role = Role.Tab) { pick(tab.id) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tab.icon, null, Modifier.size(24.dp), tint = color)
                Text(tab.label, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
