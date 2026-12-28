package kz.aiu.dariq.ui.history

import kz.aiu.dariq.ui.theme.DariqTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.R
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.ui.UiFormats

/** Visual and text for a dose state. The glyph shape differs per state, so colour is never the only cue. */
data class DoseLook(val glyph: Glyph, val label: String, val container: Color, val content: Color)

@Composable
fun doseLook(state: DoseState): DoseLook {
    val c = MaterialTheme.colorScheme
    val info = DariqTheme.colors
    return when (state) {
        DoseState.TAKEN -> DoseLook(Glyph.Check, stringResource(R.string.hist_state_taken), c.secondaryContainer, c.onSecondaryContainer)
        DoseState.SKIPPED -> DoseLook(Glyph.Close, stringResource(R.string.hist_state_skipped), c.tertiaryContainer, c.onTertiaryContainer)
        DoseState.MISSED -> DoseLook(Glyph.Alert, stringResource(R.string.hist_state_missed), c.errorContainer, c.onErrorContainer)
        DoseState.UPCOMING -> DoseLook(Glyph.Calendar, stringResource(R.string.hist_state_upcoming), info.infoContainer, info.onInfoContainer)
        DoseState.DUE -> DoseLook(Glyph.Bell, stringResource(R.string.hist_state_due), info.infoContainer, info.onInfoContainer)
        DoseState.UNMARKED -> DoseLook(Glyph.Info, stringResource(R.string.hist_state_unmarked), c.surfaceVariant, c.onSurfaceVariant)
    }
}

/** Icon and status text side by side; used on history cards and in the legend. */
@Composable
fun DoseStatusBadge(state: DoseState, modifier: Modifier = Modifier) {
    val look = doseLook(state)
    Row(modifier.background(look.container, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DariqGlyph(look.glyph, Modifier.clearAndSetSemantics { }, tint = look.content, size = 14.dp)
        Text(look.label, style = MaterialTheme.typography.labelMedium, color = look.content, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * One expected or recorded intake. Future intakes are "planned" and cannot be marked; intakes
 * that are due or passed without a mark offer Taken and Skipped, which call the ViewModel.
 */
@Composable
fun DoseHistoryCard(item: HistoryItem, formats: UiFormats, onMark: (HistoryItem, DoseStatus) -> Unit, modifier: Modifier = Modifier) {
    val look = doseLook(item.entry.state)
    val name = item.medicineName.ifEmpty { stringResource(R.string.hist_unknown_medicine) }
    val time = formats.time(item.entry.scheduledAt)
    Surface(modifier.fillMaxWidth().testTag("history-card"), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(look.container, CircleShape), contentAlignment = Alignment.Center) {
                    DariqGlyph(look.glyph, Modifier.clearAndSetSemantics { }, tint = look.content, size = 20.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.hist_scheduled_at, time) +
                        if (item.dosage.isNotEmpty()) " · ${item.dosage}" else "",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    item.entry.actualAt?.let {
                        Text(stringResource(R.string.hist_marked_at, formats.time(it)), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // Under the text, so long medicine names keep the full width.
                    DoseStatusBadge(item.entry.state, Modifier.padding(top = 4.dp))
                }
            }
            if (item.entry.state == DoseState.DUE || item.entry.state == DoseState.UNMARKED) {
                val takenDesc = stringResource(R.string.hist_mark_taken_desc, name, time)
                val skippedDesc = stringResource(R.string.hist_mark_skipped_desc, name, time)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    OutlinedButton(onClick = { onMark(item, DoseStatus.SKIPPED) },
                        modifier = Modifier.semantics { contentDescription = skippedDesc }) {
                        DariqGlyph(Glyph.Close, size = 16.dp); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.hist_mark_skipped))
                    }
                    Button(onClick = { onMark(item, DoseStatus.TAKEN) }, modifier = Modifier.semantics { contentDescription = takenDesc }) {
                        DariqGlyph(Glyph.Check, size = 16.dp); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.hist_mark_taken))
                    }
                }
            }
        }
    }
}
