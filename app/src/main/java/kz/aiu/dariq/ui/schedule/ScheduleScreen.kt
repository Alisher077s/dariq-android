package kz.aiu.dariq.ui.schedule

import kz.aiu.dariq.ui.theme.DariqTheme
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kz.aiu.dariq.NextDose
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.ScheduleRow
import kz.aiu.dariq.design.*
import kz.aiu.dariq.reminders.ReminderStatus
import kz.aiu.dariq.ui.UiFormats
import kz.aiu.dariq.ui.rememberUiFormats
import kz.aiu.dariq.weekdaysLabel
import java.time.LocalDate

/**
 * The Schedule tab: next intake, reminder permissions, a day view and the list of active and
 * disabled schedules. All data comes from DariqViewModel flows; times of intakes come from the
 * domain calculator, never from arithmetic in the UI.
 */
@Composable
fun ScheduleScreen(
    schedules: List<ScheduleRow>, next: NextDose?, reminders: ReminderStatus, permissionDenied: Boolean,
    onRequestPermission: () -> Unit, onToggle: (Schedule) -> Unit, onEdit: (Schedule) -> Unit, onDelete: (Schedule) -> Unit,
    onOpenLibrary: () -> Unit, modifier: Modifier = Modifier, syncSlot: @Composable () -> Unit = {},
) {
    val formats = rememberUiFormats()
    val today = LocalDate.now(formats.zone)
    var byDay by rememberSaveable { mutableStateOf(true) }
    var day by rememberSaveable { mutableStateOf(today.toString()) }
    val selectedDay = LocalDate.parse(day)
    val (active, disabled) = remember(schedules, today) { ScheduleUi.split(schedules, today) }
    val plan = remember(schedules, selectedDay, formats.zone) { ScheduleUi.dayPlan(schedules, selectedDay, formats.zone) }
    // Deleting asks first; the id survives rotation and the dialog closes if the schedule disappears.
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val askDelete: (Schedule) -> Unit = { pendingDelete = it.id }
    LazyColumn(modifier.fillMaxSize().testTag("schedule-screen"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle(stringResource(R.string.sched_screen_title), Modifier.contentWidth()) }
        if (schedules.isNotEmpty()) item { NextDoseCard(next, formats, Modifier.contentWidth()) }
        item { ReminderBanner(reminders, permissionDenied, onRequestPermission, Modifier.contentWidth()) }
        item { Box(Modifier.contentWidth()) { syncSlot() } }
        if (schedules.isEmpty()) {
            item {
                EmptyState(stringResource(R.string.sched_empty_title), stringResource(R.string.sched_empty_message),
                    Modifier.contentWidth().testTag("schedule-empty"), glyph = Glyph.Calendar,
                    actionLabel = stringResource(R.string.sched_open_library), onAction = onOpenLibrary)
            }
            return@LazyColumn
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.contentWidth()) {
                listOf(true to R.string.sched_view_day, false to R.string.sched_view_all).forEachIndexed { index, (value, label) ->
                    SegmentedButton(selected = byDay == value, onClick = { byDay = value },
                        shape = SegmentedButtonDefaults.itemShape(index, 2)) { Text(stringResource(label)) }
                }
            }
        }
        if (byDay) {
            item { DayStrip(today, selectedDay, formats, Modifier.contentWidth()) { day = it.toString() } }
            item { SectionHeader(formats.weekdayDate(selectedDay), Modifier.contentWidth()) }
            if (plan.isEmpty()) item {
                Text(stringResource(R.string.sched_day_empty), Modifier.contentWidth().padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(plan, key = { it.row.schedule.id + "@" + it.at.toEpochMilli() }) { dose ->
                PlannedDoseRow(dose, formats, Modifier.contentWidth().animateItem()) { onEdit(dose.row.schedule) }
            }
        } else {
            if (active.isNotEmpty()) item { SectionHeader(stringResource(R.string.sched_active), Modifier.contentWidth()) }
            items(active, key = { it.schedule.id }) { row ->
                ScheduleCard(row, today, formats, onToggle, onEdit, askDelete, Modifier.contentWidth().animateItem())
            }
            if (disabled.isNotEmpty()) item {
                SectionHeader(stringResource(R.string.sched_disabled_section), Modifier.contentWidth().padding(top = 8.dp))
            }
            items(disabled, key = { it.schedule.id }) { row ->
                ScheduleCard(row, today, formats, onToggle, onEdit, askDelete, Modifier.contentWidth().animateItem())
            }
        }
    }
    schedules.find { it.schedule.id == pendingDelete }?.let { row ->
        ConfirmationDialog(stringResource(R.string.sched_delete_title),
            stringResource(R.string.sched_delete_text, row.medicineName, formats.time(row.schedule.hour, row.schedule.minute)),
            stringResource(R.string.sched_delete), onConfirm = { pendingDelete = null; onDelete(row.schedule) },
            onDismiss = { pendingDelete = null })
    }
}

@Composable
private fun NextDoseCard(next: NextDose?, formats: UiFormats, modifier: Modifier) {
    Column(modifier.heroBackground().padding(20.dp)
        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.sched_next), color = DariqTheme.colors.onHeroMuted, style = MaterialTheme.typography.labelLarge)
        AnimatedContent(next, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "next dose") { dose ->
            if (dose == null) Column {
                Text(stringResource(R.string.sched_next_none), color = DariqTheme.colors.onHero, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.sched_next_none_help), color = DariqTheme.colors.onHeroMuted, style = MaterialTheme.typography.bodyMedium)
            } else Column {
                val at = dose.occurrence.at
                val date = at.atZone(formats.zone).toLocalDate()
                Text(formats.time(at), color = DariqTheme.colors.onHero, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(if (date == LocalDate.now(formats.zone)) stringResource(R.string.sched_today) else formats.weekdayDate(date),
                    color = DariqTheme.colors.onHeroMuted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text(dose.medicineName, color = DariqTheme.colors.onHero, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (dose.dosage.isNotBlank()) Text(dose.dosage, color = DariqTheme.colors.onHeroMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun ReminderBanner(status: ReminderStatus, permissionDenied: Boolean, onRequestPermission: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val problem = ScheduleUi.reminderProblem(status, permissionDenied)
    fun openNotificationSettings() = context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    Column(modifier.testTag("reminder-banner"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (problem) {
            ReminderProblem.PERMISSION_NEEDED -> NoticeBanner(stringResource(R.string.sched_rem_permission), glyph = Glyph.Bell,
                tone = StateTone.Warning, actionLabel = stringResource(R.string.sched_rem_allow), onAction = onRequestPermission)
            ReminderProblem.PERMISSION_DENIED -> NoticeBanner(stringResource(R.string.sched_rem_denied), glyph = Glyph.Bell,
                tone = StateTone.Error, actionLabel = stringResource(R.string.sched_rem_settings), onAction = ::openNotificationSettings)
            ReminderProblem.NOTIFICATIONS_OFF -> NoticeBanner(stringResource(R.string.sched_rem_off), glyph = Glyph.Bell,
                tone = StateTone.Error, actionLabel = stringResource(R.string.sched_rem_settings), onAction = ::openNotificationSettings)
            ReminderProblem.CHANNEL_OFF -> NoticeBanner(stringResource(R.string.sched_rem_channel), glyph = Glyph.Bell,
                tone = StateTone.Error, actionLabel = stringResource(R.string.sched_rem_settings), onAction = ::openNotificationSettings)
            ReminderProblem.INEXACT -> NoticeBanner(stringResource(R.string.sched_rem_inexact), glyph = Glyph.Clock,
                tone = StateTone.Warning,
                actionLabel = if (Build.VERSION.SDK_INT >= 31) stringResource(R.string.sched_rem_exact) else null,
                onAction = if (Build.VERSION.SDK_INT >= 31) {
                    { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, ("package:" + context.packageName).toUri())) }
                } else null)
            null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DariqGlyph(Glyph.Check, tint = MaterialTheme.colorScheme.secondary, size = 18.dp)
                Text(stringResource(R.string.sched_rem_ok), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary)
            }
        }
        Text(stringResource(R.string.sched_rem_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DayStrip(today: LocalDate, selected: LocalDate, formats: UiFormats, modifier: Modifier, pick: (LocalDate) -> Unit) {
    val days = remember(today) { (0L..13L).map { today.plusDays(it) } }
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(days, key = { it.toEpochDay() }) { date ->
            val isSelected = date == selected
            val label = stringResource(R.string.sched_pick_day, formats.weekdayDate(date))
            val colors = MaterialTheme.colorScheme
            Surface(onClick = { pick(date) }, shape = MaterialTheme.shapes.medium,
                color = if (isSelected) colors.primary else colors.surface,
                contentColor = if (isSelected) colors.onPrimary else colors.onSurface,
                tonalElevation = if (isSelected) 0.dp else 1.dp,
                modifier = Modifier.semantics { contentDescription = label; this.selected = isSelected }) {
                Column(Modifier.widthIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, formats.locale),
                        style = MaterialTheme.typography.labelMedium)
                    Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (date == today) Box(Modifier.padding(top = 2.dp).size(5.dp)
                        .background(if (isSelected) colors.onPrimary else colors.primary, RoundedCornerShape(50)))
                }
            }
        }
    }
}

@Composable
private fun PlannedDoseRow(dose: PlannedDose, formats: UiFormats, modifier: Modifier, onOpen: () -> Unit) {
    Surface(onClick = onOpen, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(formats.time(dose.at), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.widthIn(min = 64.dp))
            Column(Modifier.weight(1f)) {
                Text(dose.row.medicineName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(dose.row.schedule.dosage, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One schedule with time, medicine, dosage, days, period, status text and actions. */
@Composable
fun ScheduleCard(row: ScheduleRow, today: LocalDate, formats: UiFormats, onToggle: (Schedule) -> Unit,
    onEdit: (Schedule) -> Unit, onDelete: (Schedule) -> Unit, modifier: Modifier = Modifier) {
    val s = row.schedule
    val lifecycle = ScheduleUi.lifecycle(row, today)
    val dim = !s.enabled
    val colors = MaterialTheme.colorScheme
    Card(modifier.fillMaxWidth().testTag("schedule-card"), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = if (dim) colors.surfaceContainerLow else colors.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (dim) 0.dp else 1.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                    Text(formats.time(s.hour, s.minute), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        color = if (dim) colors.onSurfaceVariant else colors.primary)
                    Text(row.medicineName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(s.dosage, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(weekdaysLabel(s.weekdays), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(s.endDate?.let { stringResource(R.string.sched_period_range, formats.date(s.startDate), formats.date(it)) }
                        ?: stringResource(R.string.sched_period_open, formats.date(s.startDate)),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    LifecycleLabel(lifecycle, s, formats)
                }
                val toggleLabel = stringResource(if (s.enabled) R.string.sched_toggle_off else R.string.sched_toggle_on, row.medicineName)
                Switch(checked = s.enabled, onCheckedChange = { onToggle(s) },
                    modifier = Modifier.padding(horizontal = 8.dp).semantics { contentDescription = toggleLabel })
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { onEdit(s) }) {
                    DariqGlyph(Glyph.Edit, size = 18.dp); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.sched_edit))
                }
                TextButton(onClick = { onDelete(s) }, colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                    DariqGlyph(Glyph.Trash, size = 18.dp); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.sched_delete))
                }
            }
        }
    }
}

@Composable
private fun LifecycleLabel(lifecycle: ScheduleLifecycle, s: Schedule, formats: UiFormats) {
    val colors = MaterialTheme.colorScheme
    val (glyph, text, tint) = when (lifecycle) {
        ScheduleLifecycle.ACTIVE -> Triple(Glyph.Bell, stringResource(R.string.sched_state_active), colors.secondary)
        ScheduleLifecycle.DISABLED -> Triple(Glyph.Close, stringResource(R.string.sched_state_disabled), colors.onSurfaceVariant)
        ScheduleLifecycle.NOT_STARTED -> Triple(Glyph.Calendar, stringResource(R.string.sched_state_not_started, formats.date(s.startDate)), DariqTheme.colors.info)
        ScheduleLifecycle.FINISHED -> Triple(Glyph.Check, stringResource(R.string.sched_state_finished, formats.date(s.endDate.orEmpty())), colors.onSurfaceVariant)
    }
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DariqGlyph(glyph, tint = tint, size = 16.dp)
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint)
    }
}
