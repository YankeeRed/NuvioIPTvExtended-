package com.nuvio.app.features.updater

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.release_notes_advanced
import nuvio.composeapp.generated.resources.release_notes_simple
import nuvio.composeapp.generated.resources.updates_no_release_notes
import org.jetbrains.compose.resources.stringResource

/** A line of a build's notes. [Detail] lines are the in-depth part, shown under Advanced only. */
internal sealed interface ReleaseNote {
    val text: String

    data class Heading(override val text: String, val large: Boolean = false) : ReleaseNote
    data class Item(override val text: String) : ReleaseNote
    data class Detail(override val text: String) : ReleaseNote
    data class Paragraph(override val text: String) : ReleaseNote
}

/** Reads the notes' small part of Markdown: headings, "- " items, and indented "- " items as details. */
internal fun parseReleaseNotes(notes: String): List<ReleaseNote> = notes.lines().mapNotNull { line ->
    val text = line.trim()
    when {
        text.isEmpty() -> null
        text.startsWith("#") && text.trimStart('#').startsWith(" ") ->
            ReleaseNote.Heading(text.trimStart('#').trim(), large = text.startsWith("# "))
        text.startsWith("- ") || text.startsWith("* ") ->
            text.drop(2).trim().let { if (line.first().isWhitespace()) ReleaseNote.Detail(it) else ReleaseNote.Item(it) }
        else -> ReleaseNote.Paragraph(text)
    }
}

private fun withBold(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    // An unclosed ** stays as it was written.
    if (parts.size % 2 == 0) append(text) else parts.forEachIndexed { index, part ->
        if (index % 2 == 0) append(part) else withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) }
    }
}

@Composable
internal fun ReleaseNotesContent(notes: String) {
    val lines = remember(notes) { parseReleaseNotes(notes) }
    val hasDetails = remember(lines) { lines.any { it is ReleaseNote.Detail } }
    var advanced by rememberSaveable { mutableStateOf(false) }
    if (hasDetails) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !advanced,
                onClick = { advanced = false },
                label = { Text(stringResource(Res.string.release_notes_simple)) },
            )
            FilterChip(
                selected = advanced,
                onClick = { advanced = true },
                label = { Text(stringResource(Res.string.release_notes_advanced)) },
            )
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val strong = MaterialTheme.colorScheme.onSurface
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        if (lines.isEmpty()) {
            Text(
                text = stringResource(Res.string.updates_no_release_notes),
                style = MaterialTheme.typography.bodyMedium,
                color = soft,
            )
        }
        lines.forEach { line ->
            when (line) {
                is ReleaseNote.Heading -> Text(
                    text = line.text,
                    modifier = Modifier.padding(top = 6.dp),
                    style = if (line.large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    color = strong,
                    fontWeight = FontWeight.SemiBold,
                )
                is ReleaseNote.Item -> BulletText(line.text, indent = false)
                is ReleaseNote.Detail -> if (advanced) BulletText(line.text, indent = true)
                is ReleaseNote.Paragraph -> Text(withBold(line.text), style = MaterialTheme.typography.bodyMedium, color = soft)
            }
        }
    }
}

@Composable
private fun BulletText(text: String, indent: Boolean) {
    val style = if (indent) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    val color = if (indent) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.padding(start = if (indent) 16.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(if (indent) "–" else "•", style = style, color = color)
        Text(withBold(text), modifier = Modifier.weight(1f), style = style, color = color)
    }
}
