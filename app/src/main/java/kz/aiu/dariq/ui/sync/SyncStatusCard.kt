package kz.aiu.dariq.ui.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.design.ConfirmationDialog
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.PrimaryActionButton
import kz.aiu.dariq.design.SecondaryActionButton
import kz.aiu.dariq.sync.SyncPhase
import kz.aiu.dariq.sync.SyncUiState
import kz.aiu.dariq.ui.rememberUiFormats
import java.time.Instant

/** Glyph, colours and text for a sync phase; the text always states that local data is kept. */
private data class PhaseLook(val glyph: Glyph, val container: Color, val content: Color)

@Composable
private fun phaseLook(phase: SyncPhase): PhaseLook {
    val c = MaterialTheme.colorScheme
    return when (phase) {
        SyncPhase.SYNCED -> PhaseLook(Glyph.Cloud, c.secondaryContainer, c.onSecondaryContainer)
        SyncPhase.PENDING -> PhaseLook(Glyph.Refresh, c.primaryContainer, c.onPrimaryContainer)
        SyncPhase.LOCAL_ONLY -> PhaseLook(Glyph.Lock, c.surfaceVariant, c.onSurfaceVariant)
        SyncPhase.OFFLINE -> PhaseLook(Glyph.CloudOff, c.surfaceVariant, c.onSurfaceVariant)
        SyncPhase.CONFLICT -> PhaseLook(Glyph.Conflict, c.tertiaryContainer, c.onTertiaryContainer)
        SyncPhase.SESSION_EXPIRED, SyncPhase.ERROR -> PhaseLook(Glyph.Alert, c.errorContainer, c.onErrorContainer)
    }
}

/**
 * Cloud sync status for the signed-in account. Sync starts only after explicit consent; turning it
 * off never deletes local data, and deleting the cloud copy asks for confirmation first. Messages
 * are a polite live region so TalkBack reads status changes.
 */
@Composable
fun SyncStatusCard(sync: SyncUiState, onEnable: () -> Unit, onSyncNow: () -> Unit, onDisable: (eraseCloud: Boolean) -> Unit,
    onResolve: (entityId: String, keepLocal: Boolean) -> Unit, onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    val formats = rememberUiFormats()
    val phase = sync.phase
    val look = phaseLook(phase)
    var agreed by rememberSaveable { mutableStateOf(false) }
    var requested by remember { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf<Boolean?>(null) } // false = turn off, true = turn off and erase
    var showConflicts by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sync.lastSyncAt, sync.status, sync.pending) { requested = false }

    val message = when (phase) {
        SyncPhase.LOCAL_ONLY -> stringResource(R.string.sync_local_only)
        SyncPhase.SYNCED -> stringResource(R.string.sync_synced)
        SyncPhase.PENDING -> stringResource(R.string.sync_pending, sync.pending)
        SyncPhase.OFFLINE -> stringResource(R.string.sync_offline)
        SyncPhase.SESSION_EXPIRED -> stringResource(R.string.sync_session)
        SyncPhase.CONFLICT -> stringResource(R.string.sync_conflict, sync.conflicts.size)
        SyncPhase.ERROR -> if (sync.rejected > 0) pluralStringResource(R.plurals.sync_rejected, sync.rejected, sync.rejected) else stringResource(R.string.sync_error)
    }

    Card(modifier.fillMaxWidth().testTag("sync-card"), shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(look.container, CircleShape), contentAlignment = Alignment.Center) {
                    DariqGlyph(look.glyph, Modifier.clearAndSetSemantics { }, tint = look.content)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.sync_title), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(message, Modifier.testTag("sync-message"), style = MaterialTheme.typography.bodyMedium)
                    if (phase != SyncPhase.LOCAL_ONLY) Text(
                        sync.lastSyncAt?.let { stringResource(R.string.sync_last, formats.dateTime(Instant.ofEpochMilli(it))) }
                            ?: stringResource(R.string.sync_never),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (requested) Text(stringResource(R.string.sync_requested), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when (phase) {
                SyncPhase.LOCAL_ONLY -> {
                    Row(Modifier.fillMaxWidth().toggleable(agreed, role = Role.Checkbox, onValueChange = { agreed = it })
                        .testTag("sync-consent"), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = agreed, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.sync_consent), style = MaterialTheme.typography.bodySmall)
                    }
                    PrimaryActionButton(stringResource(R.string.sync_enable), onEnable, Modifier.fillMaxWidth(),
                        enabled = agreed, glyph = Glyph.Cloud)
                }
                SyncPhase.SESSION_EXPIRED ->
                    PrimaryActionButton(stringResource(R.string.sync_sign_in), onSignIn, Modifier.fillMaxWidth(), glyph = Glyph.Lock)
                SyncPhase.CONFLICT ->
                    PrimaryActionButton(stringResource(R.string.sync_compare), { showConflicts = true },
                        Modifier.fillMaxWidth().testTag("sync-compare"), glyph = Glyph.Conflict)
                else -> SecondaryActionButton(stringResource(R.string.sync_now), { requested = true; onSyncNow() },
                    Modifier.fillMaxWidth().testTag("sync-now"), glyph = Glyph.Refresh)
            }
            if (phase != SyncPhase.LOCAL_ONLY) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                    TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.sync_disable)) }
                    TextButton(onClick = { confirm = true }, colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error)) { Text(stringResource(R.string.sync_erase)) }
                }
            }
        }
    }

    when (confirm) {
        false -> ConfirmationDialog(stringResource(R.string.sync_disable_title), stringResource(R.string.sync_disable_text),
            stringResource(R.string.sync_disable), onConfirm = { confirm = null; onDisable(false) }, onDismiss = { confirm = null },
            destructive = false)
        true -> ConfirmationDialog(stringResource(R.string.sync_erase_title), stringResource(R.string.sync_erase_text),
            stringResource(R.string.sync_erase_confirm), onConfirm = { confirm = null; onDisable(true) }, onDismiss = { confirm = null })
        null -> Unit
    }
    if (showConflicts) ConflictScreen(sync.conflicts, formats, onResolve, onClose = { showConflicts = false })
}
