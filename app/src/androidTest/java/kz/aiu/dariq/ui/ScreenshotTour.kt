package kz.aiu.dariq.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import kz.aiu.dariq.EditorState
import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.NextDose
import kz.aiu.dariq.R
import kz.aiu.dariq.SearchState
import kz.aiu.dariq.SettingsScreen
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.SyncConflict
import kz.aiu.dariq.data.SyncEntity
import kz.aiu.dariq.domain.DoseEntry
import kz.aiu.dariq.domain.DoseHistory
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.Occurrence
import kz.aiu.dariq.domain.Weekdays
import kz.aiu.dariq.reminders.ReminderStatus
import kz.aiu.dariq.sync.SyncPayloads
import kz.aiu.dariq.sync.SyncUiState
import kz.aiu.dariq.ui.UiFixtures.medicine
import kz.aiu.dariq.ui.UiFixtures.row
import kz.aiu.dariq.ui.UiFixtures.schedule
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.UiFixtures.today
import kz.aiu.dariq.ui.UiFixtures.zone
import kz.aiu.dariq.ui.history.HistoryScreen
import kz.aiu.dariq.ui.medicine.LibraryScreen
import kz.aiu.dariq.ui.medicine.MedicineDetailsScreen
import kz.aiu.dariq.ui.medicine.SearchScreen
import kz.aiu.dariq.ui.schedule.ScheduleEditor
import kz.aiu.dariq.ui.schedule.ScheduleScreen
import kz.aiu.dariq.ui.sync.SyncStatusCard
import kz.aiu.dariq.ui.theme.DariQTheme
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalTime

/**
 * Renders screens with fictional data and saves PNGs for the report. It runs only when asked:
 * `-Pandroid.testInstrumentationRunnerArguments.screenshots=true`. Files go to the app's
 * files/screenshots folder on the device and are pulled with `adb exec-out run-as`.
 *
 * Without the argument the test returns at once and logs that it did nothing. A JUnit
 * assumption would be cleaner, but the Gradle connected runner reports skipped assumptions as
 * failures, which would break `connectedDebugAndroidTest`.
 */
class ScreenshotTour {
    @get:Rule val compose = createComposeRule()

    private val requested = InstrumentationRegistry.getArguments().getString("screenshots") == "true"

    private fun save(name: String, node: SemanticsNodeInteraction = compose.onRoot()) {
        compose.waitForIdle()
        val bitmap = node.captureToImage().asAndroidBitmap()
        val dir = File(UiFixtures.context.filesDir, "screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // A test may set content only once, so each scene swaps the composable inside one host.
    private var scene by mutableStateOf<@Composable () -> Unit>({})
    private var dark by mutableStateOf(false)

    private fun show(darkTheme: Boolean = false, content: @Composable () -> Unit) {
        dark = darkTheme
        scene = content
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        show(dark, content)
        save(name)
    }

    private val reminders = ReminderStatus(notificationsPermitted = true, notificationsEnabled = true,
        channelEnabled = true, exactAlarms = true)
    private val meds = listOf(medicine("test-1", "Тестовый препарат А"), medicine("test-2", "Учебный препарат Б"),
        medicine("test-3", "Демонстрационный препарат В"))
    private val rows = listOf(row(schedule("s1", 8)), row(schedule("s2", 14, "Вторая тестовая запись")),
        row(schedule("s3", 21, "Третья тестовая запись", enabled = false), "Учебный препарат Б"))

    private fun at(daysAgo: Long, hour: Int) = today.minusDays(daysAgo).atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant()
    private val history = listOf(
        HistoryItem(DoseEntry("s2", at(0, 23), DoseState.UPCOMING), "Тестовый препарат А", "Вторая тестовая запись"),
        HistoryItem(DoseEntry("s1", at(0, 8), DoseState.TAKEN, actualAt = at(0, 8).plusSeconds(600)), "Тестовый препарат А", "Тестовая запись"),
        HistoryItem(DoseEntry("s2", at(1, 14), DoseState.UNMARKED), "Тестовый препарат А", "Вторая тестовая запись"),
        HistoryItem(DoseEntry("s1", at(1, 8), DoseState.SKIPPED, actualAt = at(1, 9)), "Тестовый препарат А", "Тестовая запись"),
        HistoryItem(DoseEntry("s1", at(2, 8), DoseState.TAKEN, actualAt = at(2, 8)), "Тестовый препарат А", "Тестовая запись"),
        HistoryItem(DoseEntry("s1", at(3, 8), DoseState.TAKEN, actualAt = at(3, 8)), "Тестовый препарат А", "Тестовая запись"),
    )
    private val week get() = DoseHistory.summarize(history.map { it.entry }, today.minusDays(today.dayOfWeek.value - 1L),
        today.minusDays(today.dayOfWeek.value - 1L).plusDays(6), zone)

    @Test fun tour() {
        if (!requested) {
            android.util.Log.i("ScreenshotTour", "Skipped: pass screenshots=true to render screenshots")
            return
        }
        compose.setContent {
            DariQTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    androidx.compose.runtime.key(scene) { scene() }
                }
            }
        }
        val articles = listOf(UiFixtures.article(1, "Препараты"), UiFixtures.article(2, "Безопасность", bookmarked = true),
            UiFixtures.article(3, "Казахстан"), UiFixtures.article(4, "Здоровье"))
        shot("01_journal") { kz.aiu.dariq.journal.JournalContent(articles, kz.aiu.dariq.journal.JournalSyncState(updatedAt = System.currentTimeMillis()), {}, {}) }
        compose.onNodeWithText("Тестовый материал 1").performClick()
        save("02_journal_reader")
        shot("03_search_results") { SearchScreen(SearchState("тест", meds), {}, {}, setOf("test-1")) }
        show { SearchScreen(SearchState("тест", meds), {}, {}, emptySet()) }
        compose.onNodeWithTag("source-kz").performClick()
        compose.onNodeWithTag("kz-market-demo").performScrollTo()
        save("17_kz_market_demo")
        shot("04_search_offline") {
            SearchScreen(SearchState("тест", meds.take(1), message = "Нет связи с OpenFDA. Показаны доступные данные из кэша."), {}, {}, emptySet())
        }
        shot("05_medicine_details") {
            MedicineDetailsScreen(meds[0], saved = true, scheduleCount = 2, signedIn = true, onBack = {}, onSave = {},
                onAddSchedule = {}, onOpenSchedules = {})
        }
        shot("06_library") { LibraryScreen(meds, rows, {}, {}, {}) }

        show { ScheduleEditor(meds[0], existing = null, editor = EditorState(), onDismiss = {}) {} }
        compose.onNodeWithTag("schedule-save").performScrollTo().performClick()
        compose.onNodeWithTag("dosage").performScrollTo()
        save("07_schedule_editor_errors", compose.onNode(isDialog()))

        val next = NextDose(Occurrence("s2", today.atTime(14, 0).atZone(zone).toInstant()), "Тестовый препарат А", "Вторая тестовая запись")
        shot("08_schedule_day") {
            ScheduleScreen(rows, next, reminders, false, {}, {}, {}, {}, {}, syncSlot = {
                SyncStatusCard(SyncUiState(consent = true, lastSyncAt = System.currentTimeMillis() - 600_000), {}, {}, {}, { _, _ -> }, {})
            })
        }
        show { ScheduleScreen(rows, next, reminders, false, {}, {}, {}, {}, {}) }
        compose.onNodeWithText(str(R.string.sched_view_all)).performScrollTo().performClick()
        compose.onAllNodesWithTag("schedule-card").onFirst().performScrollTo()
        save("09_schedule_all")
        compose.onAllNodes(hasText(str(R.string.sched_delete)) and hasClickAction()).onFirst().performClick()
        save("10_delete_confirmation", compose.onNode(isDialog()))

        shot("11_history") { HistoryScreen(history, week, 0, {}, { _, _ -> }, {}) }
        show(darkTheme = true) { HistoryScreen(history, week, 0, {}, { _, _ -> }, {}) }
        compose.onNodeWithTag("history-days").performScrollTo()
        save("12_history_dark")

        shot("13_sync_states") {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                SyncStatusCard(SyncUiState(consent = false), {}, {}, {}, { _, _ -> }, {})
                SyncStatusCard(SyncUiState(consent = true, pending = 3, status = "offline"), {}, {}, {}, { _, _ -> }, {})
            }
        }
        val conflict = SyncConflict(entityId = "s1", entityType = SyncEntity.SCHEDULE, operationSeq = 1,
            localPayload = payload(8, "Тестовая запись"), localDeleted = false, serverVersion = 3, serverDeleted = false,
            serverPayload = payload(9, "Изменено на другом устройстве"))
        show { SyncStatusCard(SyncUiState(consent = true, conflicts = listOf(conflict)), {}, {}, {}, { _, _ -> }, {}) }
        compose.onNodeWithTag("sync-compare").performClick()
        save("14_sync_conflict", compose.onNode(isDialog()))

        shot("16_settings_dark", dark = true) { SettingsScreen("ru", "dark", { _, _ -> }, {}) }

        // Largest system font size: cards must wrap, not clip.
        shot("15_large_font") {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(density.density, fontScale = 2f)) {
                HistoryScreen(history.drop(2), week, 0, {}, { _, _ -> }, {})
            }
        }
    }

    private fun payload(hour: Int, dosage: String) = SyncPayloads.schedule(Schedule(id = "s1", medicineId = "m1", dosage = dosage,
        hour = hour, minute = 0, weekdays = Weekdays.ALL_MASK, startDate = today.minusDays(10).toString(), endDate = null,
        zoneId = zone.id), "server-m1").toString()
}
