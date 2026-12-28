package kz.aiu.dariq

import kz.aiu.dariq.ui.today.TodayScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExperimentalSharedTransitionApi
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
import kz.aiu.dariq.ui.schedule.ScheduleEditor
import kz.aiu.dariq.ui.schedule.ScheduleScreen
import kz.aiu.dariq.ui.theme.DariQTheme

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_FROM_REMINDER = "kz.aiu.dariq.FROM_REMINDER"
    }
    // Counts reminder taps while the app is open, so each one brings "Today" forward.
    private var reminderOpens by mutableIntStateOf(0)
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
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_FROM_REMINDER, false)) reminderOpens++
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_DariQ)
        super.onCreate(savedInstanceState)
        AppPreferences.migrateToSystemLocale(this)
        appearance = AppPreferences.theme(this)
        val fromReminder = intent.getBooleanExtra(EXTRA_FROM_REMINDER, false)
        enableEdgeToEdge()
        Reminders.channel(this)
        setContent {
            val dark = when (appearance) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            var intro by remember { mutableStateOf(savedInstanceState == null && !fromReminder) }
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
                            // From Android 13 the system recreates the activity itself.
                            if (languageChanged && Build.VERSION.SDK_INT < 33) recreate()
                        }, permissionDenied = notificationDenied, reminderOpens = reminderOpens) {
                            if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    if (intro) DariqLaunchOverlay { intro = false }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DariqApp(vm: DariqViewModel, journal: JournalViewModel, profile: ProfileViewModel, allowed: Boolean, onSettingsChange: (String, String) -> Unit,
    permissionDenied: Boolean = false, reminderOpens: Int = 0, requestPermission: () -> Unit) {
    val search by vm.search.collectAsState()
    val kzCatalog by vm.kazakhstanCatalog.collectAsState()
    val stored by vm.medicines.collectAsState(initial = emptyList())
    val saved by vm.saved.collectAsState(initial = emptyList())
    val schedules by vm.schedules.collectAsState(initial = emptyList())
    val history by vm.history.collectAsState(initial = emptyList())
    val week by vm.week.collectAsState(initial = null)
    val weekOffset by vm.weekOffset.collectAsState()
    val nextDose by vm.nextDose.collectAsState(initial = null)
    val sync by vm.sync.collectAsState(initial = kz.aiu.dariq.sync.SyncUiState())
    val reminderStatus by vm.reminderStatus.collectAsState()
    val editor by vm.editor.collectAsState()
    val feedback by vm.feedback.collectAsState()
    val context = LocalContext.current
    val profileState by profile.state.collectAsState()
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    // Null until the session is known: then a guest starts on the journal and a user on "Today".
    var tab by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var formMedicineId by rememberSaveable { mutableStateOf<String?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    // Offline start: the last server-confirmed account keeps access to its own local data.
    var localAccount by rememberSaveable { mutableStateOf(false) }
    val signedIn = profileState.user != null || localAccount
    val current = tab ?: if (signedIn) "today" else "journal"
    // What a guest wanted before being sent to sign in: a tab, or the schedule editor for a medicine.
    var pendingTab by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingMedicineId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingEditor by rememberSaveable { mutableStateOf(false) }
    // Signing in switches the database and clears search results; keep the chosen label in memory.
    var heldMedicine by remember { mutableStateOf<Medicine?>(null) }
    // The account whose sign-in was already handled, so rotation does not navigate again.
    var handledUser by rememberSaveable { mutableStateOf<String?>(null) }
    val allMedicines = remember(stored, search.results, kzCatalog.results, heldMedicine) {
        (stored + search.results + kzCatalog.results + listOfNotNull(heldMedicine)).distinctBy { it.id }
    }
    val savedIds = remember(saved) { saved.mapTo(HashSet()) { it.id } }
    val selected = allMedicines.find { it.id == selectedId }
    val formMedicine = allMedicines.find { it.id == formMedicineId }
    val editing = schedules.find { it.schedule.id == editingId }?.schedule
    val snackbar = remember { SnackbarHostState() }
    fun clearPending() { pendingTab = null; pendingMedicineId = null; pendingEditor = false }
    fun open(destination: String) { tab = destination; selectedId = null; profileOpen = false; settingsOpen = false; clearPending() }
    fun requireSignIn(tabAfter: String? = null, medicine: Medicine? = null, openEditor: Boolean = false) {
        pendingTab = tabAfter
        pendingMedicineId = medicine?.id
        pendingEditor = openEditor
        if (medicine != null) heldMedicine = medicine
        settingsOpen = false
        profileOpen = true
    }
    fun toggleSaved(medicine: Medicine, save: Boolean) {
        // The user row may not be cached yet (a fresh search result), so keep the label at hand.
        heldMedicine = medicine
        vm.saveMedicine(medicine, save)
        vm.announce(if (save) "fav-added" else "fav-removed")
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
        val wasSignedIn = handledUser != null
        handledUser = userId
        if (userId != null) {
            // Continue what the guest started; otherwise stay where the user is.
            val medicineId = pendingMedicineId
            val nextTab = pendingTab
            if (medicineId != null) {
                tab = "search"; selectedId = medicineId; profileOpen = false
                if (pendingEditor) { formMedicineId = medicineId; editingId = null; vm.resetEditor(); formOpen = true }
            } else if (nextTab != null) {
                tab = nextTab; selectedId = null; profileOpen = false
            }
            clearPending()
        } else if (wasSignedIn) { tab = "journal"; selectedId = null; clearPending(); heldMedicine = null }
    }
    LaunchedEffect(reminderOpens) { if (reminderOpens > 0) open(if (signedIn) "today" else "journal") }
    val favoriteAdded = stringResource(R.string.fav_added)
    val favoriteRemoved = stringResource(R.string.fav_removed)
    LaunchedEffect(feedback) {
        feedback?.let {
            val text = when (it) {
                "fav-added" -> favoriteAdded
                "fav-removed" -> favoriteRemoved
                else -> translate(context, it)
            }
            snackbar.showSnackbar(text); vm.clearFeedback()
        }
    }
    androidx.activity.compose.BackHandler(current == "history" && selected == null && !settingsOpen && !profileOpen) { tab = "today" }
    androidx.activity.compose.BackHandler(settingsOpen && !profileOpen) { settingsOpen = false }
    androidx.activity.compose.BackHandler(selected != null && !settingsOpen && !profileOpen) { selectedId = null }
    androidx.activity.compose.BackHandler(profileOpen) { profileOpen = false; clearPending() }

    val items = if (signedIn) listOf(
        NavItem("today", stringResource(R.string.nav_today), Glyph.Sun),
        NavItem("search", stringResource(R.string.nav_search), Glyph.Search),
        NavItem("library", stringResource(R.string.nav_mine), Glyph.Pill),
        NavItem("schedule", stringResource(R.string.nav_schedule), Glyph.Calendar),
        NavItem("journal", stringResource(R.string.nav_journal), Glyph.News),
    ) else listOf(
        NavItem("journal", stringResource(R.string.nav_journal), Glyph.Home),
        NavItem("search", stringResource(R.string.nav_search), Glyph.Search),
        NavItem("library", stringResource(R.string.nav_favorites), Glyph.Heart),
        NavItem("login", stringResource(R.string.nav_login), Glyph.User),
    )
    val route = when {
        profileOpen -> "profile"
        settingsOpen -> "settings"
        selected != null -> "medicine:${selected.id}"
        else -> "tab:$current"
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            // The details screen has its own actions and hides the bar.
            if (selected == null || profileOpen || settingsOpen) DariqNavBar(items,
                selected = when {
                    profileOpen -> if (signedIn) null else "login"
                    settingsOpen -> null
                    current == "history" -> "today"
                    else -> current
                },
                onSelect = { key ->
                    if (key == "login") { selectedId = null; settingsOpen = false; clearPending(); profileOpen = true }
                    else open(key)
                })
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!route.startsWith("medicine:")) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DariqBrand(Modifier.weight(1f))
                HeaderIcon(true, tr("Профиль")) { profileOpen = true }
                HeaderIcon(false, tr("Настройки")) { settingsOpen = true; profileOpen = false }
            }
            val routeState = rememberSaveableStateHolder()
            val motion = motionEnabled()
            SharedTransitionLayout(Modifier.weight(1f)) {
                AnimatedContent(targetState = route,
                    transitionSpec = {
                        // The old screen leaves before the new one appears, so two screens never show through each other.
                        (fadeIn(tween(if (motion) 200 else 90, delayMillis = 90))) togetherWith fadeOut(tween(90))
                    }, label = "DariQ navigation") { screen ->
                    CompositionLocalProvider(LocalSharedScope provides this@SharedTransitionLayout, LocalRouteScope provides this) {
                        // Each route keeps its own saved state (typed text, scroll) while another route is shown.
                        routeState.SaveableStateProvider(screen) {
                            if (screen == "profile") {
                                val language = AppPreferences.language(context)
                                ProfileScreen(profile, saved, close = { profileOpen = false; clearPending() },
                                    openSettings = { profileOpen = false; settingsOpen = true },
                                    openHistory = { open("history") },
                                    language = when (language) { "kk" -> "Қазақша"; "ru" -> "Русский"; "en" -> "English"
                                        else -> stringResource(R.string.language_system) },
                                    theme = tr(when (AppPreferences.theme(context)) { "light" -> "Светлая"; "dark" -> "Тёмная"; else -> "Системная" }),
                                    remindersAllowed = reminderStatus.notificationsPermitted && reminderStatus.notificationsEnabled &&
                                        reminderStatus.channelEnabled)
                            } else if (screen == "settings") {
                                SettingsScreen(AppPreferences.language(context), AppPreferences.theme(context), onSettingsChange,
                                    { settingsOpen = false }, reminderStatus)
                            } else if (screen.startsWith("medicine:")) {
                                val medicine = allMedicines.find { it.id == screen.removePrefix("medicine:") }
                                    // Route is only "medicine:" while the label exists; this guards the exit animation frame.
                                    ?: return@SaveableStateProvider
                                key(medicine.id) {
                                    MedicineDetailsScreen(medicine, saved = medicine.id in savedIds,
                                        scheduleCount = schedules.count { it.schedule.medicineId == medicine.id }, signedIn = signedIn,
                                        onBack = { selectedId = null },
                                        onSave = { toggleSaved(medicine, it) },
                                        onAddSchedule = {
                                            if (!signedIn) requireSignIn(medicine = medicine, openEditor = true)
                                            else { formMedicineId = medicine.id; editingId = null; vm.resetEditor(); formOpen = true }
                                        },
                                        onOpenSchedules = { open("schedule") })
                                }
                            } else when (screen.removePrefix("tab:")) {
                                "journal" -> JournalScreen(journal)
                                "search" -> SearchScreen(search, { vm.search(it) }, { heldMedicine = it; selectedId = it.id }, savedIds,
                                    onToggleSaved = ::toggleSaved, kazakhstanCatalog = kzCatalog,
                                    onSearchKazakhstan = vm::searchKazakhstan)
                                "library" -> LibraryScreen(saved, schedules, onOpen = { heldMedicine = it; selectedId = it.id },
                                    onFind = { tab = "search" }, onRemove = { toggleSaved(it, false) })
                                "today" -> TodayScreen(history, nextDose,
                                    onMark = { item, status -> vm.markDose(item.entry.scheduleId, item.entry.scheduledAt, status) },
                                    onHistory = { tab = "history" }, onLibrary = { tab = "library" },
                                    onSchedule = { tab = "schedule" }, onFind = { tab = "search" })
                                "schedule" -> ScheduleScreen(schedules, nextDose, reminderStatus, permissionDenied, requestPermission,
                                    onToggle = { vm.toggle(it) },
                                    onEdit = { s -> formMedicineId = s.medicineId; editingId = s.id; vm.resetEditor(); formOpen = true },
                                    onDelete = { vm.delete(it) },
                                    onOpenLibrary = { tab = "library" },
                                    syncSlot = {
                                        SyncStatusCard(sync, onEnable = { vm.setCloudSync(true) }, onSyncNow = { vm.syncNow() },
                                            onDisable = { erase -> vm.setCloudSync(false, erase) },
                                            onResolve = { id, keepLocal -> vm.resolveConflict(id, keepLocal) },
                                            onSignIn = { profileOpen = true })
                                    })
                                "history" -> HistoryScreen(history, week, weekOffset, onWeek = { vm.showWeek(it) },
                                    onMark = { item, status -> vm.markDose(item.entry.scheduleId, item.entry.scheduledAt, status) },
                                    onOpenSchedule = { tab = "schedule" })
                                else -> Unit
                            }
                        }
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
}
