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
import kz.aiu.dariq.domain.ScheduleError
import kz.aiu.dariq.domain.Weekdays
import kz.aiu.dariq.reminders.ReminderStatus
import kz.aiu.dariq.sync.SyncPhase
import kz.aiu.dariq.sync.SyncUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// Functional screens for schedule, history and sync states in the existing Material 3 style.
// Layout and visuals are Omar's to refine; the states and actions come from DariqViewModel.

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun weekdaysLabel(mask: Int): String {
    if (mask == Weekdays.ALL_MASK) return tr("Ежедневно")
    val loc = locale()
    return Weekdays.fromMask(mask).joinToString(", ") { it.getDisplayName(TextStyle.SHORT, loc) }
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

