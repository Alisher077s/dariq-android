package kz.aiu.dariq

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.ScheduleInput
import kz.aiu.dariq.data.ScheduleRow
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.domain.PeriodSummary
import kz.aiu.dariq.domain.ScheduleError
import kz.aiu.dariq.domain.Weekdays
import kz.aiu.dariq.reminders.ReminderStatus
import kz.aiu.dariq.sync.SyncPhase
import kz.aiu.dariq.sync.SyncUiState
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

// Functional screens for schedule, history and sync states in the existing Material 3 style.
// Layout and visuals are Omar's to refine; the states and actions come from DariqViewModel.

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0]

@Composable
private fun time(at: Instant): String = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale())
    .format(at.atZone(ZoneId.systemDefault()))

@Composable
private fun dateTime(at: Instant): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(locale()).format(at.atZone(ZoneId.systemDefault()))

@Composable
fun weekdaysLabel(mask: Int): String {
    if (mask == Weekdays.ALL_MASK) return tr("Ежедневно")
    val loc = locale()
    return Weekdays.fromMask(mask).joinToString(", ") { it.getDisplayName(TextStyle.SHORT, loc) }
}

@Composable
fun ScheduleTab(
    schedules: List<ScheduleRow>, next: NextDose?, reminders: ReminderStatus, sync: SyncUiState,
    notificationsAllowed: Boolean, requestPermission: () -> Unit,
    onToggle: (Schedule) -> Unit, onEdit: (Schedule) -> Unit, onDelete: (Schedule) -> Unit,
    onCloudSync: (Boolean, Boolean) -> Unit, onSyncNow: () -> Unit, onResolve: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(tr("График приёма"), style = MaterialTheme.typography.headlineSmall) }
        next?.let { dose ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(tr("Следующий приём: %s").format(dateTime(dose.occurrence.at)), style = MaterialTheme.typography.titleMedium)
                        Text("${dose.medicineName} · ${dose.dosage}")
                    }
                }
            }
        }
        if (!notificationsAllowed) item {
            Column {
                Text(tr("Для напоминаний разрешите уведомления."))
                TextButton(onClick = requestPermission) { Text(tr("Разрешить уведомления")) }
            }
        } else if (!reminders.canNotify) item {
            Column {
                Text(tr("Уведомления отключены в настройках Android."))
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text(tr("Открыть настройки")) }
            }
        }
        if (!reminders.exactAlarms) item {
            Column {
                Text(tr("Точные напоминания недоступны. Напоминание может прийти с опозданием."), style = MaterialTheme.typography.bodySmall)
                if (Build.VERSION.SDK_INT >= 31) TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
                }) { Text(tr("Разрешить точные напоминания")) }
            }
        }
        item { SyncCard(sync, onCloudSync, onSyncNow, onResolve) }
        if (schedules.isEmpty()) item { Text(tr("Откройте препарат в поиске и добавьте расписание.")) }
        items(schedules, key = { it.schedule.id }) { row ->
            val s = row.schedule
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(row.medicineName, style = MaterialTheme.typography.titleLarge)
                    Text(tr("%02d:%02d · %s").format(s.hour, s.minute, s.dosage))
                    Text(weekdaysLabel(s.weekdays) + (s.endDate?.let { " · " + tr("до %s").format(it) } ?: ""),
                        style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = s.enabled, onCheckedChange = { onToggle(s) })
                        if (!s.enabled) Text(tr("Отключено"), Modifier.padding(start = 8.dp))
                    }
                    Row {
                        TextButton(onClick = { onEdit(s) }) { Text(tr("Изменить")) }
                        TextButton(onClick = { onDelete(s) }) { Text(tr("Удалить")) }
                    }
                }
            }
        }
    }
}

@Composable
fun SyncCard(sync: SyncUiState, onCloudSync: (Boolean, Boolean) -> Unit, onSyncNow: () -> Unit, onResolve: (String, Boolean) -> Unit) {
    var agreed by rememberSaveable { mutableStateOf(false) }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Облачная синхронизация"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            when (sync.phase) {
                SyncPhase.LOCAL_ONLY -> {
                    Text(tr("Выключена. Данные хранятся только на этом устройстве."))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                        Text(tr("Разрешаю передавать мои препараты, расписания и историю приёма на сервер DariQ для синхронизации моих устройств."),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { onCloudSync(true, false) }, enabled = agreed) { Text(tr("Включить синхронизацию")) }
                }
                else -> {
                    Text(tr(when (sync.phase) {
                        SyncPhase.SYNCED -> "Синхронизировано"
                        SyncPhase.OFFLINE -> "Нет связи с сервером. Изменения сохранены и будут отправлены позже."
                        SyncPhase.SESSION_EXPIRED -> "Сессия истекла. Войдите снова — локальные данные сохранены."
                        SyncPhase.CONFLICT -> "Конфликт версий: запись изменена на другом устройстве."
                        SyncPhase.ERROR -> if (sync.rejected > 0) "Некоторые изменения отклонены сервером." else "Ошибка синхронизации. Повторите позже."
                        else -> "Ожидает отправки: %d"
                    }).let { if (sync.phase == SyncPhase.PENDING) it.format(sync.pending) else it })
                    sync.conflicts.forEach { conflict ->
                        Row {
                            TextButton(onClick = { onResolve(conflict.entityId, true) }) { Text(tr("Оставить мою версию")) }
                            TextButton(onClick = { onResolve(conflict.entityId, false) }) { Text(tr("Взять версию с сервера")) }
                        }
                    }
                    Row {
                        TextButton(onClick = onSyncNow) { Text(tr("Синхронизировать сейчас")) }
                        TextButton(onClick = { onCloudSync(false, false) }) { Text(tr("Выключить")) }
                    }
                    TextButton(onClick = { onCloudSync(false, true) }) { Text(tr("Выключить и удалить данные в облаке")) }
                }
            }
        }
    }
}

@Composable
fun HistoryTab(history: List<HistoryItem>, week: PeriodSummary?, onMark: (HistoryItem, DoseStatus) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(tr("История приёма"), style = MaterialTheme.typography.headlineSmall) }
        week?.let { summary ->
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("За неделю: принято %1\$d, пропущено %2\$d, не отмечено %3\$d")
                            .format(summary.taken, summary.skipped, summary.unmarked))
                        summary.adherencePercent?.let { Text(tr("Соблюдение графика: %d%%").format(it), fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
        if (history.isEmpty()) item { Text(tr("Отмеченные приёмы появятся здесь.")) }
        items(history, key = { it.entry.scheduleId + it.entry.scheduledAt.toEpochMilli() }) { item ->
            Card {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.medicineName.ifEmpty { tr("Препарат") }, style = MaterialTheme.typography.titleMedium)
                    Text(dateTime(item.entry.scheduledAt) + if (item.dosage.isNotEmpty()) " · ${item.dosage}" else "")
                    val label = when (item.entry.state) {
                        DoseState.TAKEN -> "Принято"
                        DoseState.SKIPPED, DoseState.MISSED -> "Пропущено"
                        DoseState.UPCOMING -> "Запланировано"
                        DoseState.DUE -> "Ожидает отметки"
                        DoseState.UNMARKED -> "Не отмечено"
                    }
                    Text(tr(label), color = MaterialTheme.colorScheme.primary)
                    item.entry.actualAt?.let { Text(tr("Отмечено в %s").format(time(it)), style = MaterialTheme.typography.bodySmall) }
                    if (item.entry.state == DoseState.DUE || item.entry.state == DoseState.UNMARKED) Row {
                        TextButton(onClick = { onMark(item, DoseStatus.TAKEN) }) { Text(tr("Принято")) }
                        TextButton(onClick = { onMark(item, DoseStatus.SKIPPED) }) { Text(tr("Пропущено")) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleDialog(medicine: Medicine, existing: Schedule?, editor: EditorState, dismiss: () -> Unit, save: (ScheduleInput) -> Unit) {
    var dosage by rememberSaveable { mutableStateOf(existing?.dosage.orEmpty()) }
    var hour by rememberSaveable { mutableStateOf((existing?.hour ?: 9).toString().padStart(2, '0')) }
    var minute by rememberSaveable { mutableStateOf((existing?.minute ?: 0).toString().padStart(2, '0')) }
    var days by rememberSaveable { mutableIntStateOf(existing?.weekdays ?: Weekdays.ALL_MASK) }
    var start by rememberSaveable { mutableStateOf(existing?.startDate ?: LocalDate.now().toString()) }
    var end by rememberSaveable { mutableStateOf(existing?.endDate.orEmpty()) }
    val h = hour.toIntOrNull()
    val m = minute.toIntOrNull()
    val startDate = runCatching { LocalDate.parse(start.trim()) }.getOrNull()
    val endDate = if (end.isBlank()) null else runCatching { LocalDate.parse(end.trim()) }.getOrNull()
    val datesValid = startDate != null && (end.isBlank() || endDate != null)
    val loc = locale()
    AlertDialog(onDismissRequest = dismiss, title = { Text(tr("Расписание")) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text(medicine.name) }
                item { Text(tr("Введите схему и дозировку, назначенные специалистом. Приложение не рассчитывает дозу.")) }
                item { OutlinedTextField(dosage, { dosage = it }, label = { Text(tr("Дозировка по назначению")) }) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(hour, { if (it.length <= 2 && it.all(Char::isDigit)) hour = it },
                            Modifier.weight(1f), label = { Text(tr("Часы")) }, singleLine = true)
                        OutlinedTextField(minute, { if (it.length <= 2 && it.all(Char::isDigit)) minute = it },
                            Modifier.weight(1f), label = { Text(tr("Минуты")) }, singleLine = true)
                    }
                }
                item { Text(tr("Дни недели"), style = MaterialTheme.typography.labelLarge) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            val bit = 1 shl (day.value - 1)
                            FilterChip(selected = days and bit != 0, onClick = { days = days xor bit },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, loc)) })
                        }
                    }
                }
                item { OutlinedTextField(start, { start = it }, label = { Text(tr("Дата начала (ГГГГ-ММ-ДД)")) }, singleLine = true) }
                item { OutlinedTextField(end, { end = it }, label = { Text(tr("Дата окончания, необязательно")) }, singleLine = true) }
                val messages = buildList {
                    if (days == 0 || ScheduleError.NO_WEEKDAYS in editor.errors) add("Выберите хотя бы один день недели.")
                    if (!datesValid) add("Проверьте формат даты: ГГГГ-ММ-ДД.")
                    else if (endDate != null && endDate.isBefore(startDate) || ScheduleError.END_BEFORE_START in editor.errors)
                        add("Дата окончания раньше даты начала.")
                    if (editor.failed) add("Не удалось сохранить изменения")
                }
                items(messages) { Text(tr(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !editor.saving && dosage.isNotBlank() && h != null && h in 0..23 && m != null && m in 0..59 &&
                days != 0 && datesValid && !(endDate != null && endDate.isBefore(startDate)),
                onClick = {
                    save(ScheduleInput(dosage, h!!, m!!, Weekdays.fromMask(days), startDate!!, endDate,
                        existing?.zoneId ?: ZoneId.systemDefault().id, existing?.enabled ?: true))
                }) { Text(tr(if (editor.saving) "Сохранение…" else "Сохранить")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Отмена")) } })
}
