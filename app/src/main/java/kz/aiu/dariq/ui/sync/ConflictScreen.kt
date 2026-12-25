package kz.aiu.dariq.ui.sync

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kz.aiu.dariq.R
import kz.aiu.dariq.data.SyncConflict
import kz.aiu.dariq.data.SyncEntity
import kz.aiu.dariq.design.DariqActionButton
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.DariqTopBar
import kz.aiu.dariq.design.EmptyState
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.SecondaryActionButton
import kz.aiu.dariq.design.contentWidth
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.ui.UiFormats
import kz.aiu.dariq.weekdaysLabel
import java.time.Instant

/**
 * Full-screen comparison of conflicting versions. Only fields that differ are listed, each with
 * the phone value and the server value in text, so the choice does not rely on colour.
 */
@Composable
fun ConflictScreen(conflicts: List<SyncConflict>, formats: UiFormats, onResolve: (String, Boolean) -> Unit, onClose: () -> Unit) {
    // Buttons of a conflict being resolved stay busy until it leaves the list; a failed call is shown
    // by the app snackbar and the buttons come back after a pause.
    var resolving by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(conflicts) { resolving = resolving.intersect(conflicts.map { it.entityId }.toSet()) }
    LaunchedEffect(resolving) { if (resolving.isNotEmpty()) { delay(15_000); resolving = emptySet() } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().testTag("conflict-screen"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                DariqTopBar(stringResource(R.string.sync_conflicts_title), onClose)
                if (conflicts.isEmpty()) {
                    EmptyState(stringResource(R.string.sync_conflicts_done), null, modifier = Modifier.fillMaxSize().padding(24.dp),
                        glyph = Glyph.Check, actionLabel = stringResource(R.string.design_close), onAction = onClose)
                    return@Column
                }
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(stringResource(R.string.sync_conflicts_intro), Modifier.contentWidth(),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(conflicts, key = { it.entityId }) { conflict ->
                        ConflictCard(conflict, formats, busy = conflict.entityId in resolving, Modifier.contentWidth()) { keepLocal ->
                            resolving = resolving + conflict.entityId
                            onResolve(conflict.entityId, keepLocal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictCard(conflict: SyncConflict, formats: UiFormats, busy: Boolean, modifier: Modifier, onChoose: (Boolean) -> Unit) {
    val view = remember(conflict) { SyncUi.compare(conflict) }
    val entity = stringResource(when (conflict.entityType) {
        SyncEntity.SCHEDULE -> R.string.sync_entity_schedule
        SyncEntity.DOSE_LOG -> R.string.sync_entity_dose
        SyncEntity.MEDICINE -> R.string.sync_entity_medicine
        SyncEntity.FAVORITE -> R.string.sync_entity_favorite
        else -> R.string.sync_entity_other
    })
    Card(modifier.fillMaxWidth().testTag("conflict-card"), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DariqGlyph(Glyph.Conflict, Modifier.clearAndSetSemantics { }, tint = MaterialTheme.colorScheme.tertiary)
                Text(entity, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            ColumnHeaders()
            val deleted = stringResource(R.string.sync_deleted)
            val kept = stringResource(R.string.sync_kept)
            if (view.localDeleted || view.serverDeleted) {
                CompareRow(stringResource(R.string.sync_entity_other),
                    if (view.localDeleted) deleted else kept, if (view.serverDeleted) deleted else kept)
            }
            view.changedRows.forEach { row ->
                CompareRow(fieldLabel(row.field), valueText(row.local, formats), valueText(row.server, formats))
            }
            when {
                !view.readable -> Text(stringResource(R.string.sync_unreadable), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                view.changedRows.isEmpty() && !view.localDeleted && !view.serverDeleted ->
                    Text(stringResource(R.string.sync_same), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val keepLocalDesc = stringResource(R.string.sync_keep_local_desc, entity)
            val keepServerDesc = stringResource(R.string.sync_keep_server_desc, entity)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DariqActionButton(stringResource(R.string.sync_keep_local), { onChoose(true) },
                    Modifier.fillMaxWidth().semantics { contentDescription = keepLocalDesc }.testTag("keep-local"),
                    enabled = !busy, loading = busy, glyph = Glyph.Check)
                SecondaryActionButton(stringResource(R.string.sync_keep_server), { onChoose(false) },
                    Modifier.fillMaxWidth().semantics { contentDescription = keepServerDesc }.testTag("keep-server"),
                    enabled = !busy, glyph = Glyph.Cloud)
            }
        }
    }
}

@Composable
private fun ColumnHeaders() {
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        Spacer(Modifier.weight(0.8f))
        Text(stringResource(R.string.sync_this_device), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.sync_server), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CompareRow(label: String, local: String, server: String) {
    val description = stringResource(R.string.sync_row_desc, label, local, server)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(0.8f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.sync_changed), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary)
        }
        Text(local, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(server, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun fieldLabel(field: ConflictField): String = stringResource(when (field) {
    ConflictField.NAME -> R.string.sync_field_name
    ConflictField.DOSAGE -> R.string.sync_field_dosage
    ConflictField.TIME -> R.string.sync_field_time
    ConflictField.WEEKDAYS -> R.string.sync_field_weekdays
    ConflictField.START -> R.string.sync_field_start
    ConflictField.END -> R.string.sync_field_end
    ConflictField.ENABLED -> R.string.sync_field_enabled
    ConflictField.STATUS -> R.string.sync_field_status
    ConflictField.SCHEDULED_AT -> R.string.sync_field_scheduled
    ConflictField.TAKEN_AT -> R.string.sync_field_taken
})

@Composable
private fun valueText(value: FieldValue, formats: UiFormats): String = when (value) {
    is FieldValue.Text -> value.value.ifBlank { stringResource(R.string.sync_none) }
    is FieldValue.Time -> formats.time(value.hour, value.minute)
    is FieldValue.Days -> weekdaysLabel(value.mask)
    is FieldValue.Date -> formats.date(value.iso)
    is FieldValue.Flag -> stringResource(if (value.on) R.string.sync_on else R.string.sync_off)
    is FieldValue.Moment -> formats.dateTime(Instant.ofEpochMilli(value.epochMillis))
    is FieldValue.Status -> when (DoseStatus.fromWire(value.wire)) {
        DoseStatus.TAKEN -> stringResource(R.string.hist_state_taken)
        DoseStatus.SKIPPED -> stringResource(R.string.hist_state_skipped)
        DoseStatus.MISSED -> stringResource(R.string.hist_state_missed)
        null -> value.wire
    }
    FieldValue.Open -> stringResource(R.string.sync_open_ended)
    FieldValue.None -> stringResource(R.string.sync_none)
}
