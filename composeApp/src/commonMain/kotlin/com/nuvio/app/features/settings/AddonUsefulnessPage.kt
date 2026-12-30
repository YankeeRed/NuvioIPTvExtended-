package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogSurface
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.streams.useful.AddonAdvice
import com.nuvio.app.features.streams.useful.AddonReason
import com.nuvio.app.features.streams.useful.AddonReport
import com.nuvio.app.features.streams.useful.AddonUsefulness
import com.nuvio.app.features.streams.useful.ENOUGH_SEARCHES
import com.nuvio.app.features.streams.useful.SourceProblem
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** What each add-on inside AIOStreams is good for. Advice only: nothing is switched off from here. */
internal fun LazyListScope.addonUsefulnessContent(isTablet: Boolean) {
    item {
        val use by remember {
            AddonUsefulness.load()
            AddonUsefulness.state
        }.collectAsStateWithLifecycle()
        val profileId = remember { ProfileRepository.activeProfileId }
        val searches = remember(use) { use.searches.filter { it.profileId == profileId } }
        val reports = remember(use) { use.reports(profileId) }
        val unnamed = searches.sumOf { it.unnamed }
        var confirming by remember { mutableStateOf(false) }
        AddonReports(
            reports = reports,
            searches = searches.size,
            namesMissing = unnamed > 0 && unnamed * 4 > unnamed + searches.sumOf { search -> search.pulls.sumOf { it.kept } },
            isTablet = isTablet,
            onClear = { confirming = true },
        )
        if (confirming) DialogSurface(
            onDismissRequest = { confirming = false },
            title = stringResource(Res.string.addon_use_clear),
            message = stringResource(Res.string.addon_use_clear_text),
        ) {
            DialogButtons {
                DialogButton(text = stringResource(Res.string.action_cancel), onClick = { confirming = false }, style = DialogButtonStyle.Secondary)
                DialogButton(
                    text = stringResource(Res.string.addon_use_clear),
                    onClick = { AddonUsefulness.clear(profileId); confirming = false },
                    style = DialogButtonStyle.Destructive,
                )
            }
        }
    }
}

@Composable
internal fun AddonReports(reports: List<AddonReport>, searches: Int, namesMissing: Boolean, isTablet: Boolean, onClear: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsGroup(isTablet = isTablet) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (reports.isEmpty()) stringResource(Res.string.addon_use_empty_title) else stringResource(Res.string.addon_use_searches, searches),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                )
                Text(
                    stringResource(if (reports.isEmpty()) Res.string.addon_use_empty else Res.string.addon_use_intro),
                    style = MaterialTheme.typography.bodyMedium, color = colors.textMuted,
                )
                if (namesMissing) Text(stringResource(Res.string.addon_use_names_missing), style = MaterialTheme.typography.bodyMedium, color = adviceColor(AddonAdvice.EXTRA))
            }
        }
        AddonAdvice.entries.forEach { advice ->
            val shown = reports.filter { it.advice == advice }
            if (shown.isNotEmpty()) SettingsSection(title = "${adviceTitle(advice)} · ${shown.size}", isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) {
                    shown.forEachIndexed { i, report ->
                        if (i > 0) SettingsGroupDivider(isTablet = isTablet)
                        AddonReportRow(report)
                    }
                }
            }
        }
        if (reports.isNotEmpty()) SettingsGroup(isTablet = isTablet) {
            SettingsNavigationRow(
                title = stringResource(Res.string.addon_use_clear),
                description = stringResource(Res.string.addon_use_clear_desc),
                isTablet = isTablet,
                onClick = onClear,
            )
        }
    }
}

@Composable
private fun AddonReportRow(report: AddonReport) {
    val colors = MaterialTheme.nuvio.colors
    var open by rememberSaveable(report.name) { mutableStateOf(false) }
    val hasMore = report.examples.isNotEmpty() || report.lastError != null
    Column(
        Modifier.fillMaxWidth().clickable(enabled = hasMore) { open = !open }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(report.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            val color = adviceColor(report.advice)
            Text(
                adviceTitle(report.advice),
                Modifier.background(color.copy(alpha = 0.16f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = color,
            )
        }
        Text(reasonText(report), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        val numbers = listOfNotNull(
            stringResource(Res.string.addon_use_found, report.found),
            stringResource(Res.string.addon_use_kept, report.kept),
            stringResource(Res.string.addon_use_wrong, report.wrong).takeIf { report.wrong > 0 },
            stringResource(Res.string.addon_use_unsure, report.unsure).takeIf { report.unsure > 0 },
            report.typicalMs?.let { ms -> stringResource(Res.string.addon_use_time, "${ms / 1000}.${ms % 1000 / 100}") },
        )
        Text(numbers.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        if (hasMore && !open) Text(stringResource(Res.string.addon_use_more), style = MaterialTheme.typography.labelMedium, color = colors.accent)
        if (open) {
            report.lastError?.let {
                Text(stringResource(Res.string.addon_use_error, it), style = MaterialTheme.typography.bodySmall, color = adviceColor(AddonAdvice.TURN_OFF))
            }
            report.examples.forEach { example ->
                Column(Modifier.padding(top = 4.dp)) {
                    Text(
                        "${example.title}: ${problemText(example.problem)}",
                        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
                        color = adviceColor(if (example.problem.certain) AddonAdvice.TURN_OFF else AddonAdvice.EXTRA),
                    )
                    Text(example.file, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                }
            }
        }
    }
}

@Composable
private fun adviceColor(advice: AddonAdvice): Color = when (advice) {
    AddonAdvice.KEEP -> Color(0xFF5CC98B)
    AddonAdvice.EXTRA -> Color(0xFFE0B252)
    AddonAdvice.TURN_OFF -> Color(0xFFF07A72)
    AddonAdvice.WAIT -> MaterialTheme.nuvio.colors.textMuted
}

@Composable
private fun adviceTitle(advice: AddonAdvice): String = stringResource(
    when (advice) {
        AddonAdvice.KEEP -> Res.string.addon_use_keep
        AddonAdvice.EXTRA -> Res.string.addon_use_extra
        AddonAdvice.TURN_OFF -> Res.string.addon_use_off
        AddonAdvice.WAIT -> Res.string.addon_use_wait
    },
)

@Composable
private fun reasonText(report: AddonReport): String = when (report.reason) {
    AddonReason.PICKED -> stringResource(Res.string.addon_use_why_picked, report.picked)
    AddonReason.ONLY_ONE -> stringResource(Res.string.addon_use_why_alone, report.alone)
    AddonReason.MANY -> stringResource(Res.string.addon_use_why_many)
    AddonReason.ERRORS -> stringResource(Res.string.addon_use_why_errors, report.failed, report.searches)
    AddonReason.NOTHING -> stringResource(Res.string.addon_use_why_nothing, report.searches)
    AddonReason.NOTHING_LEFT -> stringResource(Res.string.addon_use_why_nothing_left)
    AddonReason.WRONG -> stringResource(Res.string.addon_use_why_wrong, report.wrong, report.kept)
    AddonReason.REPEATS -> stringResource(Res.string.addon_use_why_repeats)
    AddonReason.FEW_SEARCHES -> stringResource(Res.string.addon_use_why_few, report.searches, ENOUGH_SEARCHES)
}

@Composable
private fun problemText(problem: SourceProblem): String = stringResource(
    when (problem) {
        SourceProblem.EXTRA -> Res.string.addon_use_problem_extra
        SourceProblem.WRONG_EPISODE -> Res.string.addon_use_problem_episode
        SourceProblem.NOT_A_MOVIE -> Res.string.addon_use_problem_not_movie
        SourceProblem.WRONG_YEAR -> Res.string.addon_use_problem_year
        SourceProblem.TOO_SMALL -> Res.string.addon_use_problem_small
        SourceProblem.OTHER_NUMBERING -> Res.string.addon_use_problem_numbering
        SourceProblem.OTHER_NAME -> Res.string.addon_use_problem_name
    },
)
