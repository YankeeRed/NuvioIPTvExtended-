/*
 * Copyright (C) 2026 ghbarker
 * Originally developed for Nuvio + IPTV
 * https://github.com/homelessbrian/NuvioPlusIPTV-Mobile
 *
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.nuvio.mobilemedia

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Draws past the page's side margins, so sideways rows and lists reach the edge of the screen. */
internal fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/** The rounded text box used for search and for names. With [button] null it's a search box. */
@Composable
internal fun SearchBox(value: String, label: String, update: (String) -> Unit, button: String? = null, run: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val skin = LocalMediaSkin.current
    val ground = if (skin == MediaSkin.HIFI) DisplayGround else if (skin == MediaSkin.FILM) FilmBrown else colors.surfaceVariant
    val line = if (skin == MediaSkin.FILM) FilmOrange else androidx.compose.ui.graphics.Color.Transparent
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextField(
            value, update, Modifier.weight(1f),
            placeholder = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            shape = RoundedCornerShape(if (skin == MediaSkin.PLAIN) 28.dp else 6.dp),
            leadingIcon = if (button == null) ({ Icon(Icons.Default.Search, null, tint = if (skin == MediaSkin.PLAIN) colors.onSurfaceVariant else colors.primary) }) else null,
            trailingIcon = if (value.isNotEmpty()) ({
                IconButton(onClick = { update("") }) { Icon(Icons.Default.Close, stringResource(R.string.look_clear), tint = colors.onSurfaceVariant) }
            }) else null,
            keyboardOptions = KeyboardOptions(imeAction = if (button == null) ImeAction.Search else ImeAction.Done),
            keyboardActions = KeyboardActions(onSearch = { run() }, onDone = { run() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = ground, unfocusedContainerColor = ground,
                focusedIndicatorColor = line, unfocusedIndicatorColor = line,
            ),
        )
        if (button != null) MediaButton(onClick = run, enabled = value.isNotBlank()) { Text(button) }
    }
}

/** What a page says when it has nothing to show, with one button for what to do about it. */
@Composable
internal fun MediaNotice(icon: ImageVector, title: String, message: String?, action: String? = null, run: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (film) FilmReel(null, 112.dp) { Icon(icon, null, Modifier.size(28.dp), tint = colors.primary) }
        else Box(Modifier.size(84.dp).clip(CircleShape).background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(38.dp), tint = colors.primary)
        }
        Text(title, Modifier.padding(top = 18.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = colors.onBackground, textAlign = TextAlign.Center)
        if (!message.isNullOrBlank()) Text(message, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) MediaButton(run, Modifier.padding(top = 20.dp)) { Text(action, fontWeight = FontWeight.SemiBold) }
    }
}

/** A raised box that groups one subject on a page (an account, the party link, the sleep timer). */
@Composable
internal fun MediaCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (LocalMediaSkin.current != MediaSkin.PLAIN) {
        SkinCard(modifier, content = content)
        return
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))
            .padding(16.dp),
        content = content,
    )
}

/** Grey shapes where the videos will be, breathing slowly while the page loads. */
@Composable
internal fun FeedSkeleton(cards: Int = 4) {
    val breathing = rememberInfiniteTransition(label = "loading")
    val alpha by breathing.animateFloat(.35f, .8f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "loading")
    val shade = MaterialTheme.colorScheme.surfaceVariant
    @Composable fun Shape(modifier: Modifier) = Box(modifier.background(shade.copy(alpha = alpha)))
    if (film) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), enabled = false)) {
            repeat(cards) {
                Column(Modifier.bleed(16.dp).fillMaxWidth().filmSides().padding(start = FilmSide, end = FilmSide, top = 22.dp, bottom = 26.dp)) {
                    Shape(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(5.dp)))
                    Shape(Modifier.padding(top = 14.dp).fillMaxWidth(.8f).height(14.dp).clip(RoundedCornerShape(3.dp)))
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).verticalScroll(rememberScrollState(), enabled = false)) {
        repeat(cards) {
            Shape(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)))
            Row(Modifier.padding(top = 12.dp, bottom = 22.dp)) {
                Shape(Modifier.size(38.dp).clip(CircleShape))
                Column(Modifier.padding(start = 12.dp, top = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Shape(Modifier.fillMaxWidth(.9f).height(14.dp).clip(RoundedCornerShape(7.dp)))
                    Shape(Modifier.fillMaxWidth(.55f).height(12.dp).clip(RoundedCornerShape(6.dp)))
                }
            }
        }
    }
}

/** What YouTube suggests for the words typed so far, one per line. */
@Composable
internal fun SuggestionList(suggestions: List<String>, pick: (String) -> Unit) {
    if (suggestions.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(if (LocalMediaSkin.current == MediaSkin.PLAIN) 18.dp else 6.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f))) {
        suggestions.forEach { words ->
            Row(Modifier.fillMaxWidth().clickable { pick(words) }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(words, Modifier.padding(start = 14.dp), color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
