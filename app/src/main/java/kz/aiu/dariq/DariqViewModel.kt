package kz.aiu.dariq

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kz.aiu.dariq.data.*
import kz.aiu.dariq.data.catalog.CatalogResult
import kz.aiu.dariq.data.catalog.NddaCatalog
import kz.aiu.dariq.data.catalog.toMedicine
import kz.aiu.dariq.domain.DoseEntry
import kz.aiu.dariq.domain.DoseHistory
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.domain.Occurrence
import kz.aiu.dariq.domain.OccurrenceCalculator
import kz.aiu.dariq.domain.PeriodSummary
import kz.aiu.dariq.domain.RecordedDose
import kz.aiu.dariq.domain.ScheduleError
import kz.aiu.dariq.reminders.ReminderStatus
import kz.aiu.dariq.reminders.Reminders
import kz.aiu.dariq.sync.Resolution
import kz.aiu.dariq.sync.SyncFailure
import kz.aiu.dariq.sync.SyncRepository
import kz.aiu.dariq.sync.SyncScheduler
import kz.aiu.dariq.sync.SyncUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class SearchState(val query: String = "", val results: List<Medicine> = emptyList(),
    val loading: Boolean = false, val message: String? = null)

enum class KazakhstanCatalogFailure { NOT_CONFIGURED, UNAVAILABLE }
data class KazakhstanCatalogState(val query: String = "", val results: List<Medicine> = emptyList(),
    val loading: Boolean = false, val searched: Boolean = false, val failure: KazakhstanCatalogFailure? = null)

/** Schedule form state. Input stays in the dialog until the save is confirmed by Room. */
data class EditorState(val saving: Boolean = false, val errors: List<ScheduleError> = emptyList(),
    val failed: Boolean = false, val savedId: String? = null)

data class HistoryItem(val entry: DoseEntry, val medicineName: String, val dosage: String)

data class NextDose(val occurrence: Occurrence, val medicineName: String, val dosage: String)

@OptIn(ExperimentalCoroutinesApi::class)
class DariqViewModel(app: Application) : AndroidViewModel(app) {
    private val owner = MutableStateFlow<String?>(null)
    private fun dbFor(id: String?) = DariqDatabase.forOwner(getApplication(), id)

    /** Ticks every minute so "upcoming" turns into "waiting for a mark" without user action. */
    private val minute = flow { while (true) { emit(Instant.now()); delay(60_000) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Instant.now())

    val medicines = owner.flatMapLatest { dbFor(it).medicines().all() }
    val saved = owner.flatMapLatest { dbFor(it).medicines().saved() }
    val schedules = owner.flatMapLatest { dbFor(it).schedules().rows() }
    val logs = owner.flatMapLatest { dbFor(it).doseLogs().all() }

    /** Expected intakes of the last 14 days and today joined with real marks, newest first. */
    val history: Flow<List<HistoryItem>> = owner.flatMapLatest { id ->
        val db = dbFor(id)
        combine(db.schedules().everything(), db.medicines().all(), db.doseLogs().all(), minute) { all, meds, marks, now ->
            val zone = ZoneId.systemDefault()
            val from = LocalDate.now(zone).minusDays(13).atStartOfDay(zone).toInstant()
            val until = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant()
            val expected = OccurrenceCalculator.range(all.associate { it.id to it.rule() }, from, until)
            val recorded = marks.filter { it.scheduledAt in from.toEpochMilli() until until.toEpochMilli() }.map { it.toRecorded() }
            val byId = all.associateBy { it.id }
            val names = meds.associate { it.id to it.name }
            DoseHistory.merge(expected, recorded, now).map { entry ->
                val schedule = byId[entry.scheduleId]
                HistoryItem(entry, schedule?.let { names[it.medicineId] }.orEmpty(), schedule?.dosage.orEmpty())
            }
        }
    }

    /** Monday-to-Sunday counts in the device zone; adherence only counts intakes that were due. */
    private val weekShift = MutableStateFlow(0)
    /** 0 is the current week, -1 the previous one; the statistics card switches weeks with it. */
    val weekOffset = weekShift.asStateFlow()
    fun showWeek(offset: Int) { weekShift.value = offset.coerceIn(-52, 0) }

    val week: Flow<PeriodSummary> = combine(owner, weekShift) { id, shift -> id to shift }.flatMapLatest { (id, shift) ->
        val db = dbFor(id)
        combine(db.schedules().everything(), db.doseLogs().all(), minute) { all, marks, now ->
            val zone = ZoneId.systemDefault()
            val monday = LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(shift.toLong())
            val from = monday.atStartOfDay(zone).toInstant()
            val until = monday.plusDays(7).atStartOfDay(zone).toInstant()
            val expected = OccurrenceCalculator.range(all.associate { it.id to it.rule() }, from, until)
            val recorded = marks.filter { it.scheduledAt in from.toEpochMilli() until until.toEpochMilli() }.map { it.toRecorded() }
            DoseHistory.summarize(DoseHistory.merge(expected, recorded, now), monday, monday.plusDays(6), zone)
        }
    }

    val nextDose: Flow<NextDose?> = combine(schedules, minute) { rows, now ->
        val byId = rows.associateBy { it.schedule.id }
        OccurrenceCalculator.next(rows.associate { it.schedule.id to it.schedule.rule() }, now)?.let { occurrence ->
            byId[occurrence.scheduleId]?.let { NextDose(occurrence, it.medicineName, it.schedule.dosage) }
        }
    }

    val sync: Flow<SyncUiState> = owner.flatMapLatest { id ->
        if (id == null) flowOf(SyncUiState()) else SyncRepository(getApplication(), id).state()
    }

    private val mutableReminderStatus = MutableStateFlow(Reminders.status(app))
    val reminderStatus = mutableReminderStatus.asStateFlow()

    /** Call from onResume: permissions and channel settings change outside the app. */
    fun refreshReminderStatus() {
        val app = getApplication<Application>()
        val before = mutableReminderStatus.value
        mutableReminderStatus.value = Reminders.status(app)
        // Exact alarm access may have been granted in settings: re-register with the new precision.
        if (before.exactAlarms != mutableReminderStatus.value.exactAlarms) {
            val account = owner.value
            viewModelScope.launch(Dispatchers.IO) { Reminders.restoreAll(app, account) }
        }
    }

    fun switchOwner(id: String?) {
        val app = getApplication<Application>()
        if (owner.value == id && DariqDatabase.activeOwner(app) == id) return
        val previous = DariqDatabase.activeOwner(app)
        owner.value = id
        mutableSearch.value = SearchState()
        mutableKazakhstanCatalog.value = KazakhstanCatalogState()
        mutableEditor.value = EditorState()
        weekShift.value = 0
        Reminders.clearVisible(app)
        viewModelScope.launch(Dispatchers.IO) {
            DariqDatabase.activate(app, id)
            if (previous != null && previous != id) {
                Reminders.cancelOwner(app, previous)
                SyncScheduler.stop(app, previous)
            }
            if (id != null && DariqDatabase.activeOwner(app) == id) {
                runCatching { LocalStore(dbFor(id)).adoptFavorites(dbFor(null)) }
                Reminders.restoreAll(app, id)
                SyncScheduler.requestSync(app, id)
            }
        }
    }

    private val mutableSearch = MutableStateFlow(SearchState())
    val search = mutableSearch.asStateFlow()
    private val mutableKazakhstanCatalog = MutableStateFlow(KazakhstanCatalogState())
    val kazakhstanCatalog = mutableKazakhstanCatalog.asStateFlow()
    private val kazakhstanCatalogClient by lazy(LazyThreadSafetyMode.NONE) { NddaCatalog.create() }
    private val mutableFeedback = MutableStateFlow<String?>(null)
    val feedback = mutableFeedback.asStateFlow()
    private val mutableEditor = MutableStateFlow(EditorState())
    val editor = mutableEditor.asStateFlow()
    fun clearFeedback() { mutableFeedback.value = null }
    /** A short confirmation for the snackbar; a key the UI turns into text. */
    fun announce(key: String) { mutableFeedback.value = key }
    fun resetEditor() { mutableEditor.value = EditorState() }

    fun search(query: String) {
        if (mutableSearch.value.loading || query.isBlank()) return
        val account = owner.value
        val store = LocalStore(dbFor(account))
        mutableSearch.value = SearchState(query = query, loading = true)
        viewModelScope.launch {
            val state = try {
                val result = MedicineRepository(store).search(query)
                SearchState(query, result, message = if (result.isEmpty()) "Ничего не найдено" else null)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val local = runCatching { store.searchLocal(query) }.getOrDefault(emptyList())
                SearchState(query, local, message = when ((e as? OpenFdaException)?.failure) {
                    SearchFailure.OFFLINE -> "Нет связи с OpenFDA. Показаны доступные данные из кэша."
                    SearchFailure.RATE_LIMITED -> "Слишком много запросов к OpenFDA. Показаны данные из кэша."
                    else -> "Ошибка запроса OpenFDA. Показаны доступные данные из кэша."
                })
            }
            // A result for an account that signed out meanwhile is dropped, not shown to the next one.
            if (owner.value == account) mutableSearch.value = state
        }
    }

    /** Queries the official Kazakhstan register proxy and stores only returned reference fields locally. */
    fun searchKazakhstan(query: String) {
        if (mutableKazakhstanCatalog.value.loading || query.isBlank()) return
        val account = owner.value
        val store = LocalStore(dbFor(account))
        mutableKazakhstanCatalog.value = KazakhstanCatalogState(query = query, loading = true, searched = true)
        viewModelScope.launch {
            val state = try {
                when (val result = kazakhstanCatalogClient.search(query.trim())) {
                    is CatalogResult.Found -> {
                        val medicines = result.entries.mapNotNull { it.toMedicine() }
                        val cached = withContext(Dispatchers.IO) { store.cacheMedicines(medicines) }
                        KazakhstanCatalogState(query, cached, searched = true)
                    }
                    CatalogResult.NotConfigured -> KazakhstanCatalogState(query, localCatalog(store, query), searched = true,
                        failure = KazakhstanCatalogFailure.NOT_CONFIGURED)
                    CatalogResult.Unavailable -> KazakhstanCatalogState(query, localCatalog(store, query), searched = true,
                        failure = KazakhstanCatalogFailure.UNAVAILABLE)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { KazakhstanCatalogState(query, localCatalog(store, query), searched = true,
                failure = KazakhstanCatalogFailure.UNAVAILABLE) }
            if (owner.value == account) mutableKazakhstanCatalog.value = state
        }
    }

    private suspend fun localCatalog(store: LocalStore, query: String): List<Medicine> =
        runCatching { withContext(Dispatchers.IO) { store.searchLocal(query) } }.getOrDefault(emptyList())
            .filter { it.source == MedicineSource.KAZAKHSTAN_REGISTER }

    fun saveMedicine(medicine: Medicine, saved: Boolean) = change { store, account ->
        store.setSaved(medicine, saved)
        SyncScheduler.requestSync(getApplication(), account)
    }

    fun saveSchedule(medicine: Medicine, input: ScheduleInput, existingId: String? = null) {
        if (mutableEditor.value.saving) return
        val account = owner.value
        val store = LocalStore(dbFor(account))
        mutableEditor.value = EditorState(saving = true)
        viewModelScope.launch {
            mutableEditor.value = try {
                val schedule = withContext(Dispatchers.IO) {
                    store.saveSchedule(medicine, input, existingId).also {
                        Reminders.refresh(getApplication(), account, it)
                        SyncScheduler.requestSync(getApplication(), account)
                    }
                }
                mutableFeedback.value = "Расписание сохранено"
                EditorState(savedId = schedule.id)
            } catch (e: CancellationException) { throw e }
            catch (e: ScheduleValidationException) { EditorState(errors = e.errors) }
            catch (_: Exception) { EditorState(failed = true) }
        }
    }

    /**
     * Creates one schedule per intake time from the editor, in order. Uses the same editor state as
     * [saveSchedule]; a failure keeps the dialog open with the user's input.
     */
    fun saveSchedules(medicine: Medicine, inputs: List<ScheduleInput>) {
        if (inputs.size == 1) return saveSchedule(medicine, inputs.single())
        if (mutableEditor.value.saving || inputs.isEmpty()) return
        val account = owner.value
        val store = LocalStore(dbFor(account))
        mutableEditor.value = EditorState(saving = true)
        viewModelScope.launch {
            mutableEditor.value = try {
                val saved = withContext(Dispatchers.IO) {
                    store.db.withTransaction { inputs.map { store.saveSchedule(medicine, it) } }.onEach {
                        Reminders.refresh(getApplication(), account, it)
                    }.also { SyncScheduler.requestSync(getApplication(), account) }
                }
                mutableFeedback.value = "Расписание сохранено"
                EditorState(savedId = saved.last().id)
            } catch (e: CancellationException) { throw e }
            catch (e: ScheduleValidationException) { EditorState(errors = e.errors) }
            catch (_: Exception) { EditorState(failed = true) }
        }
    }

    fun toggle(schedule: Schedule) = change { store, account ->
        store.setEnabled(schedule.id, !schedule.enabled)?.let { Reminders.refresh(getApplication(), account, it) }
        SyncScheduler.requestSync(getApplication(), account)
    }

    fun delete(schedule: Schedule) = change { store, account ->
        store.archive(schedule.id)?.let { Reminders.refresh(getApplication(), account, it) }
        SyncScheduler.requestSync(getApplication(), account)
        mutableFeedback.value = "Расписание удалено"
    }

    /** Marks an intake from the app, same rules as the notification buttons. */
    fun markDose(scheduleId: String, at: Instant, status: DoseStatus) = change { store, account ->
        val result = store.markDose(scheduleId, at.toEpochMilli(), status)
        if (account != null) Reminders.cancelNotification(getApplication(), account, scheduleId)
        if (result is MarkResult.Recorded) SyncScheduler.requestSync(getApplication(), account)
    }

    fun setCloudSync(enabled: Boolean, deleteCloudData: Boolean = false) = network { repo -> repo.setConsent(enabled, deleteCloudData) }
    fun syncNow() { SyncScheduler.requestSync(getApplication(), owner.value) }
    fun resolveConflict(entityId: String, keepLocal: Boolean) =
        network { repo -> repo.resolve(entityId, if (keepLocal) Resolution.KEEP_LOCAL else Resolution.KEEP_SERVER) }

    private fun network(block: suspend (SyncRepository) -> Unit) {
        val account = owner.value ?: return
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { block(SyncRepository(getApplication(), account)) } }
            catch (e: CancellationException) { throw e }
            catch (e: SyncFailure) {
                mutableFeedback.value = when (e) {
                    SyncFailure.SessionExpired -> "Сессия истекла. Войдите снова — локальные данные сохранены."
                    is SyncFailure.Transient, SyncFailure.NotConfigured -> "Нет связи с сервером. Изменения сохранены и будут отправлены позже."
                    else -> "Ошибка синхронизации. Повторите позже."
                }
            } catch (_: Exception) { mutableFeedback.value = "Ошибка синхронизации. Повторите позже." }
        }
    }

    /** Runs a write against the account that was active when the user acted, even if it changes meanwhile. */
    private fun change(block: suspend (LocalStore, String?) -> Unit) {
        val account = owner.value
        val store = LocalStore(dbFor(account))
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { block(store, account) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutableFeedback.value = "Не удалось сохранить изменения" }
        }
    }

    private fun DoseLog.toRecorded() = RecordedDose(id, scheduleId, Instant.ofEpochMilli(scheduledAt),
        DoseStatus.fromWire(status) ?: DoseStatus.SKIPPED, actualTakenAt?.let(Instant::ofEpochMilli))
}
