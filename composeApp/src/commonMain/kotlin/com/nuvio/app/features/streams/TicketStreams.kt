package com.nuvio.app.features.streams

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.ui.HomeTicketColors
import com.nuvio.app.core.ui.LocalTicketLook
import com.nuvio.app.core.ui.LocalVerticalBarPadding
import com.nuvio.app.core.ui.TicketPalette
import com.nuvio.app.core.ui.TicketProgress
import com.nuvio.app.core.ui.TicketShape
import com.nuvio.app.core.ui.TicketTag
import com.nuvio.app.core.ui.TicketThemed
import com.nuvio.app.core.ui.TicketTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.tearLine
import com.nuvio.app.features.debrid.DebridStreamVisualTag
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.downloads.smartDownloadSizeBytes
import com.nuvio.app.features.home.ticket.StubLine
import com.nuvio.app.features.home.ticket.ticketMinutes
import com.nuvio.app.features.streams.quality.QualitySettingsState
import com.nuvio.app.features.streams.quality.StreamQualityRank
import com.nuvio.app.features.usenet.isLabelBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.source_bad
import nuvio.composeapp.generated.resources.streams_episode_badge
import nuvio.composeapp.generated.resources.ticket_source_best
import nuvio.composeapp.generated.resources.ticket_source_instant
import nuvio.composeapp.generated.resources.ticket_sources_instant
import nuvio.composeapp.generated.resources.ticket_sources_many
import nuvio.composeapp.generated.resources.ticket_sources_one
import nuvio.composeapp.generated.resources.ticket_time_left
import org.jetbrains.compose.resources.stringResource

/** The sources page in the colors of the title it was opened from. */
@Composable
internal fun TicketStreamsTheme(pictures: List<String?>, content: @Composable () -> Unit) {
    if (LocalTicketLook.current) TicketThemed(pictures.firstNotNullOfOrNull { HomeTicketColors.of(it) } ?: TicketPalette.Amber, content)
    else content()
}

// ---- What a source says about itself ----

private val instantMark = Regex("""⚡|\[[A-Z]{2,3}\+\]""")
private val notInstantMark = Regex("""⏳|\[[A-Z]{2,3} download\]""", RegexOption.IGNORE_CASE)

/** True when the file is already in the debrid account, as far as the source or its add-on says. */
internal fun StreamItem.playsInstantly(): Boolean {
    if (isNotice) return false
    if (cloudFileKey != null || debridCacheStatus?.state == StreamDebridCacheState.CACHED || clientResolve?.isCached == true) return true
    val text = listOfNotNull(name, title, description).joinToString(" ")
    return instantMark.containsMatchIn(text) && !notInstantMark.containsMatchIn(text)
}

/** The stub of a source. Any of it can be missing. */
internal data class SourceStub(val quality: String?, val release: String?, val bytes: Long?) {
    val isEmpty: Boolean get() = quality == null && release == null && bytes == null
}

private fun StreamTags.said(group: StreamFilterGroup): List<String> = this[group].orEmpty().filter { it != STREAM_FILTER_UNKNOWN }

internal fun sourceStub(stream: StreamItem): SourceStub {
    if (stream.isNotice) return SourceStub(null, null, null)
    val tags = StreamFilters.tags(stream)
    return SourceStub(
        quality = tags.said(StreamFilterGroup.RESOLUTION).firstOrNull()?.let { if (it == "2160p") "4K" else it },
        release = tags.said(StreamFilterGroup.SOURCE).firstOrNull(),
        bytes = smartDownloadSizeBytes(stream.behaviorHints.videoSize, listOf(stream.name, stream.title, stream.description)),
    )
}

/** Small marks for what its name says, for sources that have no badges of their own. */
internal fun sourceMarks(stream: StreamItem): List<String> {
    if (stream.isNotice) return emptyList()
    val tags = StreamFilters.tags(stream)
    return tags.said(StreamFilterGroup.VIDEO).filter { it != DebridStreamVisualTag.SDR.label } + tags.said(StreamFilterGroup.CODEC) + tags.said(StreamFilterGroup.AUDIO)
}

/** The source the quality rules put first, once every add-on has answered. Null when there is nothing to choose from. */
@Composable
internal fun rememberBestSource(groups: List<AddonStreamGroup>, loading: Boolean, settings: QualitySettingsState): StreamItem? {
    val marks by BadSources.marked.collectAsStateWithLifecycle()
    var best by remember { mutableStateOf<StreamItem?>(null) }
    LaunchedEffect(groups, loading, settings, marks) {
        best = if (loading) null else {
            val sources = groups.map { group -> group.copy(streams = group.streams.filter { !it.isNotice && it.hasPlayableSource && !BadSources.isBad(it) }) }
            if (sources.sumOf { it.streams.size } < 2) null
            else withContext(Dispatchers.Default) { runCatching { StreamQualityRank.sortGroups(sources, combined = true, label = "", settings = settings).firstOrNull()?.streams?.firstOrNull() }.getOrNull() }
        }
    }
    return best
}

// ---- The page ----

/** What stands on the picture: the episode, its show, its name and when it was out. */
@Composable
internal fun TicketStreamsHeader(season: Int?, episode: Int?, name: String, show: String, logo: String?, facts: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    Column(
        modifier.fillMaxWidth().heightIn(min = 250.dp).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(LocalVerticalBarPadding.current).padding(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
    ) {
        if (season != null && episode != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                TicketTag(stringResource(Res.string.streams_episode_badge, season, episode), size = 17.sp)
                Text(show, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TicketTitle(name, if (name.length <= 28) 34.sp else 28.sp, maxLines = 2)
        } else {
            var noLogo by remember(logo) { mutableStateOf(logo.isNullOrBlank()) }
            if (noLogo) TicketTitle(show, 40.sp, maxLines = 2)
            else AsyncImage(
                logo, show, Modifier.height(84.dp).fillMaxWidth(0.7f), alignment = Alignment.CenterStart, contentScale = ContentScale.Fit, onError = { noLogo = true },
            )
        }
        if (!facts.isNullOrBlank()) Text(facts, style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** When it was out and how long it is, if the details page it came from still knows. */
@Composable
internal fun rememberSourceFacts(metaType: String, metaId: String, season: Int?, episode: Int?): String? {
    val known = remember(metaType, metaId, season, episode) {
        val meta = MetaDetailsRepository.peek(metaType, metaId) ?: return@remember null
        if (episode == null) meta.releaseInfo to null
        else meta.videos.firstOrNull { it.season == season && it.episode == episode }?.let { video -> video.released?.let(::formatReleaseDateForDisplay) to video.runtime?.takeIf { it > 0 } }
    } ?: return null
    return listOfNotNull(known.first?.takeIf { it.isNotBlank() }, known.second?.let { ticketMinutes(it).lowercase() }).joinToString(" · ").ifEmpty { null }
}

/** Where it goes on, with how much is left when its length is known. */
@Composable
internal fun TicketResume(text: String, progress: Float?, minutesLeft: Int?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.nuvio.colors
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(colors.surfaceCard)) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TicketTitle(text, 21.sp, Modifier.weight(1f).padding(top = 2.dp))
            if (minutesLeft != null) Text(
                stringResource(Res.string.ticket_time_left, ticketMinutes(minutesLeft).lowercase()),
                style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1,
            )
        }
        if (progress != null) TicketProgress(progress)
    }
}

/** The name of an add-on with how many sources it found. */
@Composable
internal fun TicketSourcesHeading(name: String, streams: List<StreamItem>, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val sources = remember(streams) { streams.filterNot { it.isNotice } }
    val instant = remember(sources) { sources.count { it.playsInstantly() } }
    Row(modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TicketTitle(name, 25.sp, Modifier.weight(1f, fill = false).padding(top = 2.dp))
        if (sources.isNotEmpty()) Text(
            listOfNotNull(
                if (sources.size == 1) stringResource(Res.string.ticket_sources_one) else stringResource(Res.string.ticket_sources_many, sources.size),
                if (instant > 0) stringResource(Res.string.ticket_sources_instant, instant) else null,
            ).joinToString(" · "),
            Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1,
        )
        Spacer(Modifier.weight(0.01f))
        trailing()
    }
}

@Composable
private fun SourceMark(text: String, lit: Boolean = false) {
    val colors = MaterialTheme.nuvio.colors
    val shape = RoundedCornerShape(3.dp)
    Row(
        Modifier.heightIn(min = 20.dp).clip(shape)
            .then(if (lit) Modifier.background(colors.accent) else Modifier.border(1.dp, colors.textPrimary.copy(alpha = 0.18f), shape))
            .padding(start = if (lit) 3.dp else 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (lit) colors.onAccent else colors.textPrimary
        if (lit) Icon(Icons.Rounded.Bolt, null, Modifier.size(14.dp), tint = ink)
        Text(text, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

/**
 * A source as a ticket: quality, release type and size on the stub, all its text beside it. One that says none of the
 * three has no stub.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TicketStreamCard(
    stream: StreamItem,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    best: Boolean = false,
    outlined: Boolean = false,
    showAddonLogo: Boolean = false,
    badgePlacement: StreamBadgePlacement = StreamBadgePlacement.BOTTOM,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.nuvio.colors
    val partyLabel = LocalStreamHighlight.current(stream)
    val marks by BadSources.marked.collectAsStateWithLifecycle()
    val bad = remember(stream, marks) { BadSources.isBad(stream) }
    val stub = remember(stream) { sourceStub(stream) }
    val instant = remember(stream) { stream.playsInstantly() }
    val said = remember(stream) { sourceMarks(stream) }
    val stubWidth = 84.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
    val ticket = if (stub.isEmpty) null else TicketShape(corner = 4.dp, notch = 8.dp, cut = stubWidth, horizontal = false)
    val shape = ticket ?: RoundedCornerShape(4.dp)
    val line = if (best || outlined) colors.accent.copy(alpha = 0.65f) else null
    val badges: @Composable () -> Unit = {
        val pictures = stream.badges.filter { it.imageURL.isNotBlank() }
        val labels = stream.badges.filter { it.isLabelBadge() }
        if (instant || pictures.isNotEmpty() || labels.isNotEmpty() || said.isNotEmpty()) Row(
            Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (instant) SourceMark(stringResource(Res.string.ticket_source_instant), lit = true)
            labels.forEach { StreamLabelBadge(it) }
            pictures.forEach { StreamBadgeImage(it) }
            if (pictures.isEmpty() && labels.isEmpty()) said.forEach { SourceMark(it) }
        }
    }
    Box(
        modifier.fillMaxWidth().clip(shape).alpha(if (bad) 0.5f else 1f).background(colors.surfaceCard)
            .then(if (ticket != null) Modifier.tearLine(ticket, colors.accent.copy(alpha = 0.75f)) else Modifier)
            .then(if (line != null) Modifier.border(1.5.dp, line, shape) else Modifier)
            .then(if (onClick != null) Modifier.combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick) else Modifier),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = if (ticket != null) 92.dp else 64.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ticket != null) Column(
                Modifier.width(stubWidth).padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                stub.quality?.let { TicketTitle(it, 29.sp, color = colors.accent) }
                stub.release?.let { StubLine(it, colors.textMuted, maxLines = 2) }
                stub.bytes?.let { bytes ->
                    if (stub.quality == null) TicketTitle(formatBytes(bytes), 21.sp, color = colors.accent)
                    else Text(formatBytes(bytes), fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1)
                }
            }
            Column(
                Modifier.weight(1f).padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = if (best) 24.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (badgePlacement == StreamBadgePlacement.TOP) badges()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(stream.streamLabel, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    if (bad) Text(stringResource(Res.string.source_bad), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error, maxLines = 1)
                    if (partyLabel != null) Text(partyLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                stream.streamSubtitle?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 12.sp, lineHeight = 17.sp, color = colors.textMuted) }
                if (badgePlacement == StreamBadgePlacement.BOTTOM) badges()
            }
            if (showAddonLogo) Column(Modifier.width(54.dp).padding(end = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!stream.addonLogo.isNullOrBlank()) AsyncImage(stream.addonLogo, stream.addonName, Modifier.size(28.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Fit)
                Text(stream.addonName, Modifier.padding(top = 2.dp), fontSize = 10.sp, lineHeight = 12.sp, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (best) Box(
            Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(topStart = 4.dp)).background(colors.accent).padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 2.dp),
        ) { TicketTitle(stringResource(Res.string.ticket_source_best), 14.sp, color = colors.onAccent) }
    }
}
