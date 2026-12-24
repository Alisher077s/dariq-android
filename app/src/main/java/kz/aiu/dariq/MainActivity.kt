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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kz.aiu.dariq.data.*
import kz.aiu.dariq.design.*
import kz.aiu.dariq.journal.*
import kz.aiu.dariq.profile.*
import kz.aiu.dariq.reminders.Reminders
import kz.aiu.dariq.ui.history.HistoryScreen
import kz.aiu.dariq.ui.sync.SyncStatusCard
import kz.aiu.dariq.ui.medicine.*
import kz.aiu.dariq.ui.rememberUiFormats
import kz.aiu.dariq.ui.schedule.ScheduleEditor
import kz.aiu.dariq.ui.schedule.ScheduleScreen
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
    // True after the user refused the runtime permission; the UI then points to system settings.
    private var notificationDenied by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationAllowed = it
        notificationDenied = !it
        vm.refreshReminderStatus()
    }
    override fun onResume() {
        super.onResume()
        notificationAllowed = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        vm.refreshReminderStatus()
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
                        }, permissionDenied = notificationDenied) {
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
fun DariqApp(vm: DariqViewModel, journal: JournalViewModel, profile: ProfileViewModel, allowed: Boolean, onSettingsChange: (String, String) -> Unit,
    permissionDenied: Boolean = false, requestPermission: () -> Unit) {
    val search by vm.search.collectAsState()
    val stored by vm.medicines.collectAsState(initial = emptyList())
    val saved by vm.saved.collectAsState(initial = emptyList())
    val schedules by vm.schedules.collectAsState(initial = emptyList())
    val logs by vm.logs.collectAsState(initial = emptyList())
    val history by vm.history.collectAsState(initial = emptyList())
    val week by vm.week.collectAsState(initial = null)
    val weekOffset by vm.weekOffset.collectAsState()
    val nextDose by vm.nextDose.collectAsState(initial = null)
    val sync by vm.sync.collectAsState(initial = kz.aiu.dariq.sync.SyncUiState())
    val reminderStatus by vm.reminderStatus.collectAsState()
    val editor by vm.editor.collectAsState()
    val feedback by vm.feedback.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val profileState by profile.state.collectAsState()
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var formMedicineId by rememberSaveable { mutableStateOf<String?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    // Offline start: the last server-confirmed account keeps access to its own local data.
    var localAccount by rememberSaveable { mutableStateOf(false) }
    val signedIn = profileState.user != null || localAccount
    // What a guest wanted before being sent to sign in: a tab, or the schedule editor for a medicine.
    var pendingTab by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingMedicineId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingEditor by rememberSaveable { mutableStateOf(false) }
    // Signing in switches the database and clears search results; keep the chosen label in memory.
    var heldMedicine by remember { mutableStateOf<Medicine?>(null) }
    // The account whose sign-in was already handled, so rotation does not navigate again.
    var handledUser by rememberSaveable { mutableStateOf<String?>(null) }
    val allMedicines = remember(stored, search.results, heldMedicine) {
        (stored + search.results + listOfNotNull(heldMedicine)).distinctBy { it.id }
    }
    val savedIds = remember(saved) { saved.mapTo(HashSet()) { it.id } }
    val selected = allMedicines.find { it.id == selectedId }
    val formMedicine = allMedicines.find { it.id == formMedicineId }
    val editing = schedules.find { it.schedule.id == editingId }?.schedule
    val snackbar = remember { SnackbarHostState() }
    fun clearPending() { pendingTab = null; pendingMedicineId = null; pendingEditor = false }
    fun requireSignIn(tabAfter: Int? = null, medicine: Medicine? = null, openEditor: Boolean = false) {
        pendingTab = tabAfter
        pendingMedicineId = medicine?.id
        pendingEditor = openEditor
        if (medicine != null) heldMedicine = medicine
        settingsOpen = false
        profileOpen = true
    }
    LaunchedEffect(profileState.user?.id, profileState.restoring, profileState.restoreDeferred) {
        if (profileState.restoring) return@LaunchedEffect
        if (profileState.restoreDeferred && profileState.user == null) {
            // A saved session exists but the server is unreachable: open only the account that was
            // last confirmed by the server on this phone. A 401 later clears the session and this access.
            val confirmed = DariqDatabase.activeOwner(context)
            localAccount = confirmed != null
            if (confirmed != null) vm.switchOwner(confirmed)
            return@LaunchedEffect
        }
        localAccount = false
        val userId = profileState.user?.id
        vm.switchOwner(userId)
        if (userId == handledUser) return@LaunchedEffect
        handledUser = userId
        if (userId != null) {
            // Continue what the guest started; otherwise stay where the user is.
            val medicineId = pendingMedicineId
            val nextTab = pendingTab
            if (medicineId != null) {
                tab = 1; selectedId = medicineId; profileOpen = false
                if (pendingEditor) { formMedicineId = medicineId; editingId = null; vm.resetEditor(); formOpen = true }
            } else if (nextTab != null) {
                tab = nextTab; selectedId = null; profileOpen = false
            }
            clearPending()
        } else { tab = 0; selectedId = null; clearPending(); heldMedicine = null }
    }
    LaunchedEffect(feedback) {
        feedback?.let { snackbar.showSnackbar(translate(context, it)); vm.clearFeedback() }
    }
    androidx.activity.compose.BackHandler(settingsOpen && !profileOpen) { settingsOpen = false }
    androidx.activity.compose.BackHandler(selected != null && !settingsOpen && !profileOpen) { selectedId = null }
    androidx.activity.compose.BackHandler(profileOpen) { profileOpen = false; clearPending() }
    // A short landscape phone needs the height for content; the decorative footer goes first.
    val compactHeight = LocalConfiguration.current.screenHeightDp < 480
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                if (!compactHeight) DariqFooter()
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    listOf("Журнал", "Поиск", "Препараты", "График", "История").forEachIndexed { i, title ->
                        val active = tab == i && selected == null && !settingsOpen && !profileOpen
                        NavigationBarItem(selected = active,
                            onClick = {
                                if (i >= 2 && !signedIn) requireSignIn(tabAfter = i)
                                else { tab = i; selectedId = null; settingsOpen = false; profileOpen = false; clearPending() }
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
            val routeState = rememberSaveableStateHolder()
            val route = when {
                profileOpen -> "profile"
                settingsOpen -> "settings"
                selected != null -> "medicine:${selected.id}"
                else -> "tab:$tab"
            }
            AnimatedContent(targetState = route, modifier = Modifier.weight(1f),
                transitionSpec = {
                    // Tabs slide in the direction of the bar; nested screens come from the right and leave to it.
                    val forward = routeDepth(targetState) >= routeDepth(initialState)
                    val sign = if (forward) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { sign * it / 14 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(tween(220)) { -sign * it / 14 })
                }, label = "DariQ navigation") { screen ->
            // Each route keeps its own saved state (typed text, scroll) while another route is shown.
            routeState.SaveableStateProvider(screen) {
            if (screen == "profile") {
                ProfileScreen(profile, saved, schedules, logs, close = { profileOpen = false; clearPending() },
                    openSearch = { profileOpen = false; tab = 1; selectedId = null },
                    openSchedule = { profileOpen = false; tab = 3; selectedId = null })
            } else if (screen == "settings") {
                SettingsScreen(AppPreferences.language(context), AppPreferences.theme(context), onSettingsChange) {
                    settingsOpen = false
                }
            } else if (screen.startsWith("medicine:")) {
                val selected = allMedicines.find { it.id == screen.removePrefix("medicine:") }
                    // Route is only "medicine:" while the label exists; this guards the exit animation frame.
                    ?: return@SaveableStateProvider
                key(selected.id) {
                    MedicineDetailsScreen(selected, saved = selected.id in savedIds,
                        scheduleCount = schedules.count { it.schedule.medicineId == selected.id }, signedIn = signedIn,
                        onBack = { selectedId = null },
                        onSave = { save -> if (!signedIn) requireSignIn(medicine = selected) else vm.saveMedicine(selected, save) },
                        onAddSchedule = {
                            if (!signedIn) requireSignIn(medicine = selected, openEditor = true)
                            else { formMedicineId = selected.id; editingId = null; vm.resetEditor(); formOpen = true }
                        },
                        onOpenSchedules = { selectedId = null; tab = 3 })
                }
            } else when (screen.removePrefix("tab:").toIntOrNull()) {
                0 -> JournalScreen(journal)
                1 -> SearchScreen(search, { vm.search(it) }, { selectedId = it.id }, savedIds)
                2 -> LibraryScreen(saved, schedules, onOpen = { selectedId = it.id }, onFind = { tab = 1 },
                    onRemove = { vm.saveMedicine(it, false) })
                3 -> ScheduleScreen(schedules, nextDose, reminderStatus, permissionDenied, requestPermission,
                    onToggle = { vm.toggle(it) },
                    onEdit = { s -> formMedicineId = s.medicineId; editingId = s.id; vm.resetEditor(); formOpen = true },
                    onDelete = { deleteId = it.id },
                    onOpenLibrary = { tab = 2 },
                    syncSlot = {
                        SyncStatusCard(sync, onEnable = { vm.setCloudSync(true) }, onSyncNow = { vm.syncNow() },
                            onDisable = { erase -> vm.setCloudSync(false, erase) },
                            onResolve = { id, keepLocal -> vm.resolveConflict(id, keepLocal) },
                            onSignIn = { profileOpen = true })
                    })
                4 -> HistoryScreen(history, week, weekOffset, onWeek = { vm.showWeek(it) },
                    onMark = { item, status -> vm.markDose(item.entry.scheduleId, item.entry.scheduledAt, status) },
                    onOpenSchedule = { tab = 3 })
                else -> Unit
            }
            }
            }
        }
    }
    // The dialog stays open with the typed values until Room confirms the save.
    LaunchedEffect(editor.savedId) { if (editor.savedId != null) { formOpen = false; vm.resetEditor() } }
    if (formOpen && formMedicine != null) {
        ScheduleEditor(formMedicine, editing, editor, onDismiss = { formOpen = false; vm.resetEditor() }) { inputs ->
            if (editing != null) vm.saveSchedule(formMedicine, inputs.single(), editing.id)
            else vm.saveSchedules(formMedicine, inputs)
        }
    }
    schedules.find { it.schedule.id == deleteId }?.let { row ->
        val formats = rememberUiFormats()
        ConfirmationDialog(stringResource(R.string.sched_delete_title),
            stringResource(R.string.sched_delete_text, row.medicineName, formats.time(row.schedule.hour, row.schedule.minute)),
            stringResource(R.string.sched_delete), onConfirm = { vm.delete(row.schedule); deleteId = null },
            onDismiss = { deleteId = null })
    }
}

/** Order of routes for the transition direction: tabs left to right, then nested screens. */
internal fun routeDepth(route: String): Int = route.removePrefix("tab:").toIntOrNull() ?: 10
