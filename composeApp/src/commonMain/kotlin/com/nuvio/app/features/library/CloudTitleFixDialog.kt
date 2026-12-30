package com.nuvio.app.features.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudTitle
import com.nuvio.app.features.cloud.CloudTitleGroup
import com.nuvio.app.features.cloud.CloudTitles
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.TitleLookup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Picks the right movie or show for what is in the cloud. [onPick] gets null to look it up again. */
@Composable
internal fun CloudTitleFixDialog(
    group: CloudTitleGroup,
    onPick: (List<CloudLibraryItem>, CloudTitle?) -> Unit,
    onDismiss: () -> Unit,
) {
    // An unknown file can write its name in several ways: all of them are tried until something else is typed.
    val release = remember(group.key) { CloudTitles.namesOf(group.items.first()) }
    val names = remember(group.key) { release?.second.orEmpty().filter { '(' !in it }.ifEmpty { listOf(group.items.first().name) }.take(4) }
    var query by remember(group.key) { mutableStateOf(names.first()) }
    var found by remember(group.key) { mutableStateOf<List<MetaPreview>?>(null) }
    var chosen by remember(group.key) { mutableStateOf(group.items.map { it.stableKey }.toSet()) }
    val items = group.items.filter { it.stableKey in chosen }

    LaunchedEffect(group.key, query) {
        found = null
        val wanted = query.trim()
        if (wanted.length < 2) {
            found = emptyList()
            return@LaunchedEffect
        }
        delay(500)
        found = try {
            TitleLookup.suggest(
                names = if (wanted == names.first()) names else listOf(wanted),
                series = release?.first?.isSeries?.takeIf { it },
                year = release?.first?.year,
            ).take(MAX_SHOWN)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (group.title == null) Res.string.cloud_fix_unknown else Res.string.cloud_fix_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (group.items.size > 1) {
                    Text(stringResource(Res.string.cloud_fix_which), style = MaterialTheme.typography.bodySmall)
                    group.items.forEach { item ->
                        fun toggle() {
                            chosen = if (item.stableKey in chosen) chosen - item.stableKey else chosen + item.stableKey
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { toggle() },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = item.stableKey in chosen, onCheckedChange = { toggle() })
                            Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    Text(group.items.first().name, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.cloud_fix_search)) },
                    trailingIcon = if (query.isEmpty()) null else {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.compose_search_clear))
                            }
                        }
                    },
                )
                if (names.size > 1) CloudFixNames(names, query.trim()) { query = it }
                val results = found
                when {
                    results == null -> CircularProgressIndicator(modifier = Modifier.size(24.dp).align(Alignment.CenterHorizontally))
                    results.isEmpty() -> Text(stringResource(Res.string.cloud_fix_nothing), style = MaterialTheme.typography.bodySmall)
                    else -> results.forEach { title ->
                        FixResult(title, enabled = items.isNotEmpty()) {
                            onPick(items, CloudTitle(title.id, title.type, title.name, title.poster, title.releaseInfo))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        dismissButton = {
            TextButton(enabled = items.isNotEmpty(), onClick = { onPick(items, null) }) { Text(stringResource(Res.string.cloud_fix_reset)) }
        },
    )
}

/** The other ways the file writes its name, to search for one of them with a tap. */
@Composable
internal fun CloudFixNames(names: List<String>, chosen: String, onChoose: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(Res.string.cloud_fix_names), style = MaterialTheme.typography.bodySmall)
        names.forEach { name ->
            val isChosen = name == chosen
            Text(
                text = name,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (isChosen) 0.18f else 0.07f))
                    .clickable { onChoose(name) }.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun FixResult(title: MetaPreview, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AsyncImage(
            model = title.poster,
            contentDescription = null,
            modifier = Modifier.size(width = 40.dp, height = 60.dp).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title.name, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val kind = stringResource(if (title.type == "movie") Res.string.cloud_fix_movie else Res.string.cloud_fix_show)
            Text(listOfNotNull(kind, title.releaseInfo).joinToString(" • "), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private const val MAX_SHOWN = 20
