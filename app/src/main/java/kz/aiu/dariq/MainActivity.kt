package kz.aiu.dariq

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kz.aiu.dariq.data.*
import kz.aiu.dariq.design.*
import kz.aiu.dariq.journal.*
import kz.aiu.dariq.profile.*
import kz.aiu.dariq.reminders.Reminders
import kz.aiu.dariq.ui.theme.DariQTheme
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    private var appearance by mutableStateOf("system")
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppPreferences.localized(newBase))
    }
    private val vm: DariqViewModel by viewModels()
    private val journal: JournalViewModel by viewModels()
    private val profile: ProfileViewModel by viewModels()
    private var notificationAllowed by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { notificationAllowed = it }
    override fun onResume() {
        super.onResume()
        notificationAllowed = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_DariQ)
        super.onCreate(savedInstanceState)
        appearance = AppPreferences.theme(this)
        enableEdgeToEdge()
        Reminders.channel(this)
        setContent {
            val dark = when (appearance) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            var intro by remember { mutableStateOf(savedInstanceState == null) }
            LaunchedEffect(dark, intro) {
                val bars = if (dark || intro) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            DariQTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().then(if (intro) Modifier.clearAndSetSemantics { } else Modifier)) {
                        DariqApp(vm, journal, profile, notificationAllowed, onSettingsChange = { language, theme ->
                            val languageChanged = language != AppPreferences.language(this@MainActivity)
                            AppPreferences.save(this@MainActivity, language, theme)
                            appearance = theme
                            if (languageChanged) recreate()
                        }) {
                            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    if (intro) DariqLaunchOverlay { intro = false }
                }
            }
        }
    }
}

@Composable
fun DariqApp(vm: DariqViewModel, journal: JournalViewModel, profile: ProfileViewModel, allowed: Boolean, onSettingsChange: (String, String) -> Unit, requestPermission: () -> Unit) {
    val search by vm.search.collectAsState()
    val stored by vm.medicines.collectAsState(initial = emptyList())
    val saved by vm.saved.collectAsState(initial = emptyList())
    val schedules by vm.schedules.collectAsState(initial = emptyList())
    val logs by vm.logs.collectAsState(initial = emptyList())
    val feedback by vm.feedback.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val profileState by profile.state.collectAsState()
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var formMedicineId by rememberSaveable { mutableStateOf<String?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val allMedicines = (stored + search.results).distinctBy { it.id }
    val selected = allMedicines.find { it.id == selectedId }
    val formMedicine = allMedicines.find { it.id == formMedicineId }
    val editing = schedules.find { it.schedule.id == editingId }?.schedule
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(profileState.user?.id, profileState.restoring, profileState.restoreDeferred) {
        if (profileState.restoring || profileState.restoreDeferred) return@LaunchedEffect
        vm.switchOwner(profileState.user?.id)
        if (profileState.user != null) profileOpen = true
        else { tab = 0; selectedId = null }
    }
    LaunchedEffect(feedback) {
        feedback?.let { snackbar.showSnackbar(it); vm.clearFeedback() }
    }
    androidx.activity.compose.BackHandler(settingsOpen && !profileOpen) { settingsOpen = false }
    androidx.activity.compose.BackHandler(selected != null && !settingsOpen && !profileOpen) { selectedId = null }
    androidx.activity.compose.BackHandler(profileOpen) { profileOpen = false }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                DariqFooter()
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    listOf("Журнал", "Поиск", "Препараты", "График", "История").forEachIndexed { i, title ->
                        val active = tab == i && selected == null && !settingsOpen && !profileOpen
                        NavigationBarItem(selected = active,
                            onClick = {
                                if (i >= 2 && profileState.user == null) profileOpen = true
                                else { tab = i; selectedId = null; settingsOpen = false; profileOpen = false }
                            },
                            icon = { NavigationIcon(i, active) },
                            label = { Text(tr(title), maxLines = 1, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                DariqBrand(Modifier.weight(1f))
                HeaderIcon(true, tr("Профиль")) { profileOpen = true }
                HeaderIcon(false, tr("Настройки")) { settingsOpen = true; profileOpen = false }
            }
            val route = when {
                profileOpen -> "profile"
                settingsOpen -> "settings"
                selected != null -> "medicine:${selected.id}"
                else -> "tab:$tab"
            }
            AnimatedContent(targetState = route, modifier = Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 16 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(tween(220)) { -it / 16 })
                }, label = "DariQ navigation") { screen ->
            if (screen == "profile") {
                ProfileScreen(profile, saved, schedules, logs, close = { profileOpen = false },
                    openSearch = { profileOpen = false; tab = 1; selectedId = null },
                    openSchedule = { profileOpen = false; tab = 3; selectedId = null })
            } else if (screen == "settings") {
                SettingsScreen(AppPreferences.language(context), AppPreferences.theme(context), onSettingsChange) {
                    settingsOpen = false
                }
            } else if (screen.startsWith("medicine:")) {
                val selected = allMedicines.find { it.id == screen.removePrefix("medicine:") }
                    ?: return@AnimatedContent
                key(selected.id) {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item { TextButton(onClick = { selectedId = null }) { Text(tr("← Назад")) } }
                        item { Text(selected.name, style = MaterialTheme.typography.headlineMedium) }
                        item { SourceNotice() }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { if (profileState.user == null) profileOpen = true else vm.saveMedicine(selected, !saved.any { it.id == selected.id }) }) {
                                    Text(tr(if (saved.any { it.id == selected.id }) "Убрать" else "Сохранить"))
                                }
                                OutlinedButton(onClick = {
                                    if (profileState.user == null) profileOpen = true
                                    else { formMedicineId = selected.id; editingId = null; formOpen = true }
                                }) { Text(tr("Расписание")) }
                            }
                        }
                        listOf("Название вещества" to selected.generic, "Производитель" to selected.manufacturer,
                            "Действующие вещества" to selected.ingredients, "Показания" to selected.indications,
                            "Предупреждения" to selected.warnings, "Противопоказания" to selected.contraindications
                        ).forEach { (title, value) ->
                            item {
                                Column {
                                    Text(tr(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(value.ifBlank { tr("Нет данных в источнике") }, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            } else when (screen.removePrefix("tab:").toIntOrNull()) {
                0 -> JournalScreen(journal)
                1 -> SearchPage(search, { vm.search(it) }, { selectedId = it.id })
                2 -> MedicineList(saved, "Сохранённых препаратов пока нет", { selectedId = it.id })
                3 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text(tr("График приёма"), style = MaterialTheme.typography.headlineSmall) }
                    if (!allowed) item {
                        Column {
                            Text(tr("Для напоминаний разрешите уведомления."))
                            TextButton(onClick = requestPermission) { Text(tr("Разрешить уведомления")) }
                        }
                    }
                    item { Text(tr("Напоминания могут задерживаться из-за ограничений Android."), style = MaterialTheme.typography.bodySmall) }
                    if (schedules.isEmpty()) item { Text(tr("Откройте препарат в поиске и добавьте расписание.")) }
                    items(schedules, key = { it.schedule.id }) { row ->
                        val s = row.schedule
                        Card {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(row.medicineName, style = MaterialTheme.typography.titleLarge)
                                Text(tr("%02d:%02d · %s").format(s.hour, s.minute, s.dosage))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = s.enabled, onCheckedChange = { vm.toggle(s) })
                                    Text(tr(if (s.enabled) "Ежедневно" else "Отключено"), Modifier.padding(start = 8.dp))
                                }
                                Row {
                                    TextButton(onClick = { formMedicineId = s.medicineId; editingId = s.id; formOpen = true }) { Text(tr("Изменить")) }
                                    TextButton(onClick = { deleteId = s.id }) { Text(tr("Удалить")) }
                                }
                            }
                        }
                    }
                }
                4 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { Text(tr("История приёма"), style = MaterialTheme.typography.headlineSmall) }
                    if (logs.isEmpty()) item { Text(tr("Отмеченные приёмы появятся здесь.")) }
                    items(logs, key = { it.id }) { log ->
                        val name = schedules.find { it.schedule.id == log.scheduleId }?.medicineName ?: "Препарат"
                        Card { Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text(DateFormat.getDateTimeInstance().format(Date(log.scheduledAt)))
                            Text(tr(log.status), color = MaterialTheme.colorScheme.primary)
                        } }
                    }
                }
                else -> Unit
            }
            }
        }
    }
    if (formOpen && formMedicine != null) {
        ScheduleDialog(formMedicine, editing, { formOpen = false }) { dosage, hour, minute ->
            vm.saveSchedule(formMedicine, dosage, hour, minute, editing)
            formOpen = false
        }
    }
    deleteId?.let { id ->
        AlertDialog(onDismissRequest = { deleteId = null }, title = { Text(tr("Удалить расписание?")) },
            text = { Text(tr("Связанная история приёма также будет удалена.")) },
            confirmButton = { TextButton(onClick = {
                schedules.find { it.schedule.id == id }?.let { vm.delete(it.schedule) }; deleteId = null
            }) { Text(tr("Удалить")) } },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text(tr("Отмена")) } })
    }
}

@Composable
fun SourceNotice() {
    Text(tr("Источник: OpenFDA, США. Данные справочные и могут отличаться от инструкций в Казахстане. Следуйте назначению специалиста."),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun SearchPage(state: SearchState, search: (String) -> Unit, open: (Medicine) -> Unit) {
    var query by rememberSaveable { mutableStateOf(state.query) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(tr("Поиск препарата"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold) }
        item {
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text(tr("Название или вещество")) }, singleLine = true)
        }
        item { DariqActionButton(tr("Найти в OpenFDA"), { search(query) },
            Modifier.fillMaxWidth(), enabled = query.isNotBlank() && !state.loading, loading = state.loading) }
        item { SourceNotice() }
        if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.message?.let { item { Text(tr(it), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        items(state.results, key = { it.id }) { MedicineCard(it, open) }
    }
}

@Composable
fun MedicineList(medicines: List<Medicine>, empty: String, open: (Medicine) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(tr("Мои препараты"), style = MaterialTheme.typography.headlineSmall) }
        if (medicines.isEmpty()) item { Text(tr(empty)) }
        items(medicines, key = { it.id }) { MedicineCard(it, open) }
    }
}

@Composable
fun MedicineCard(medicine: Medicine, open: (Medicine) -> Unit) {
    Card(Modifier.fillMaxWidth().clickable { open(medicine) }, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(medicine.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (medicine.generic.isNotBlank()) Text(medicine.generic, style = MaterialTheme.typography.bodyMedium)
            if (medicine.manufacturer.isNotBlank()) Text(medicine.manufacturer, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ScheduleDialog(medicine: Medicine, existing: Schedule?, dismiss: () -> Unit, save: (String, Int, Int) -> Unit) {
    var dosage by remember { mutableStateOf(existing?.dosage.orEmpty()) }
    var hour by remember { mutableStateOf((existing?.hour ?: 9).toString().padStart(2, '0')) }
    var minute by remember { mutableStateOf((existing?.minute ?: 0).toString().padStart(2, '0')) }
    val h = hour.toIntOrNull()
    val m = minute.toIntOrNull()
    AlertDialog(onDismissRequest = dismiss, title = { Text(tr("Расписание")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(medicine.name)
                Text(tr("Введите назначенную специалистом схему. Повтор каждый день."))
                OutlinedTextField(dosage, { dosage = it }, label = { Text(tr("Дозировка по назначению")) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(hour, { if (it.length <= 2 && it.all(Char::isDigit)) hour = it },
                        Modifier.weight(1f), label = { Text(tr("Часы")) }, singleLine = true)
                    OutlinedTextField(minute, { if (it.length <= 2 && it.all(Char::isDigit)) minute = it },
                        Modifier.weight(1f), label = { Text(tr("Минуты")) }, singleLine = true)
                }
            }
        },
        confirmButton = { TextButton(enabled = dosage.isNotBlank() && h != null && h in 0..23 && m != null && m in 0..59,
            onClick = { save(dosage, h!!, m!!) }) { Text(tr("Сохранить")) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Отмена")) } })
}
