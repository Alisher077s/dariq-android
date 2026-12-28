package kz.aiu.dariq.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.domain.ScheduleError
import kz.aiu.dariq.domain.Weekdays
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** DAO and transaction behaviour on a throw-away in-memory database. */
@RunWith(AndroidJUnit4::class)
class LocalStoreTest {
    private val zone = ZoneId.of("Asia/Almaty")
    private val now = LocalDateTime.parse("2026-12-23T09:30").atZone(zone).toInstant()
    private lateinit var db: DariqDatabase
    private lateinit var store: LocalStore
    private val medicine = Medicine("fda-1", "Example Relief", "examplium", "Maker", "Examplium 10 mg", "", "", "")
    private val daily = ScheduleInput("1 таблетка", 9, 0, Weekdays.ALL, LocalDate.parse("2026-12-01"), null, zone.id)

    @Before fun open() {
        db = DariqDatabase.build(InstrumentationRegistry.getInstrumentation().targetContext, null)
        store = LocalStore(db, Clock.fixed(now, ZoneOffset.UTC))
    }

    @After fun close() = db.close()

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test fun guestFavoritesMoveToTheAccountOnce() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val guest = DariqDatabase.build(context, null)
        val other = DariqDatabase.build(context, null)
        try {
            LocalStore(guest, Clock.fixed(now, ZoneOffset.UTC)).setSaved(medicine, true)
            assertEquals(1, store.adoptFavorites(guest))
            assertEquals(listOf("fda-1"), db.medicines().saved().first().map { it.id })
            assertTrue(guest.medicines().saved().first().isEmpty())
            assertTrue(guest.sync().operations().isEmpty())
            // Repeating it changes nothing, and a second account gets nothing.
            assertEquals(0, store.adoptFavorites(guest))
            assertEquals(0, LocalStore(other).adoptFavorites(guest))
            assertEquals(1, db.medicines().saved().first().size)
        } finally { guest.close(); other.close() }
    }

    @Test fun scheduleAndOutboxAreWrittenTogetherInDependencyOrder() = runBlocking {
        val schedule = store.saveSchedule(medicine, daily)
        val queue = db.sync().operations()
        assertEquals(listOf(SyncEntity.MEDICINE, SyncEntity.SCHEDULE), queue.map { it.entityType })
        assertEquals(schedule.id, queue[1].entityId)
        assertEquals(db.medicines().medicine("fda-1")!!.syncId, queue[0].entityId)
    }

    @Test fun editsBeforeSendingMergeIntoOneOperation() = runBlocking {
        val schedule = store.saveSchedule(medicine, daily)
        store.saveSchedule(medicine, daily.copy(hour = 20, weekdays = setOf(DayOfWeek.MONDAY)), schedule.id)
        store.setEnabled(schedule.id, false)
        assertEquals(1, db.sync().operationsFor(schedule.id).size)
        val stored = db.schedules().schedule(schedule.id)!!
        assertEquals(20, stored.hour)
        assertEquals(Weekdays.toMask(setOf(DayOfWeek.MONDAY)), stored.weekdays)
        assertEquals(false, stored.enabled)
    }

    @Test fun invalidScheduleWritesNothing() = runBlocking {
        try {
            store.saveSchedule(medicine, daily.copy(endDate = LocalDate.parse("2026-11-01")))
            fail("expected validation error")
        } catch (e: ScheduleValidationException) {
            assertEquals(listOf(ScheduleError.END_BEFORE_START), e.errors)
        }
        assertTrue(db.schedules().rows().first().isEmpty())
        assertTrue(db.sync().operations().isEmpty())
    }

    @Test fun archiveHidesScheduleButKeepsHistory() = runBlocking {
        val schedule = store.saveSchedule(medicine, daily)
        store.markDose(schedule.id, at("2026-12-23T09:00"), DoseStatus.TAKEN)
        store.archive(schedule.id)
        assertTrue(db.schedules().rows().first().isEmpty())
        assertTrue(db.schedules().active().isEmpty())
        val history = db.doseLogs().history(0, Long.MAX_VALUE).first()
        assertEquals("Example Relief", history.single().medicineName)
        assertTrue(db.sync().operationsFor(schedule.id).single().deleted)
    }

    @Test fun repeatedAndConcurrentMarksStoreOneRecord() = runBlocking {
        val schedule = store.saveSchedule(medicine, daily)
        val intake = at("2026-12-23T09:00")
        val results = (1..8).map { i ->
            async(Dispatchers.IO) { store.markDose(schedule.id, intake, if (i % 2 == 0) DoseStatus.TAKEN else DoseStatus.SKIPPED) }
        }.awaitAll()
        assertEquals(1, results.count { it is MarkResult.Recorded })
        assertEquals(7, results.count { it is MarkResult.AlreadyMarked })
        assertEquals(1, db.doseLogs().all().first().size)
        assertEquals(1, db.sync().operations().count { it.entityType == SyncEntity.DOSE_LOG })
    }

    @Test fun takenStoresActualTimeAndSkipDoesNot() = runBlocking {
        val schedule = store.saveSchedule(medicine, daily)
        val taken = store.markDose(schedule.id, at("2026-12-23T09:00"), DoseStatus.TAKEN) as MarkResult.Recorded
        assertEquals(now.toEpochMilli(), taken.log.actualTakenAt)
        val skipped = store.markDose(schedule.id, at("2026-12-22T09:00"), DoseStatus.SKIPPED) as MarkResult.Recorded
        assertEquals(null, skipped.log.actualTakenAt)
        assertEquals("skipped", skipped.log.status)
    }

    @Test fun staleOrInventedIntakesAreRejected() = runBlocking {
        val schedule = store.saveSchedule(medicine, daily)
        assertEquals(MarkResult.Stale, store.markDose(schedule.id, at("2026-12-23T09:05"), DoseStatus.TAKEN)) // not an intake time
        assertEquals(MarkResult.Stale, store.markDose(schedule.id, at("2026-12-24T09:00"), DoseStatus.SKIPPED)) // far future
        assertEquals(MarkResult.Stale, store.markDose("00000000-0000-4000-8000-000000000000", at("2026-12-23T09:00"), DoseStatus.TAKEN))
        store.setEnabled(schedule.id, false)
        assertEquals(MarkResult.Stale, store.markDose(schedule.id, at("2026-12-23T09:00"), DoseStatus.TAKEN))
        assertTrue(db.doseLogs().all().first().isEmpty())
    }

    @Test fun cacheRefreshUpdatesTextAndKeepsUserData() = runBlocking {
        store.setSaved(medicine, true)
        val schedule = store.saveSchedule(medicine, daily)
        val before = db.medicines().medicine("fda-1")!!
        val refreshed = store.cacheMedicines(listOf(medicine.copy(warnings = "New warning from the label")))
        val after = db.medicines().medicine("fda-1")!!
        assertEquals("New warning from the label", after.warnings)
        assertEquals(before.syncId, after.syncId)
        assertEquals(listOf("fda-1"), db.medicines().saved().first().map { it.id })
        assertEquals(schedule.id, db.schedules().rows().first().single().schedule.id)
        assertEquals("New warning from the label", refreshed.single().warnings)
    }

    @Test fun duplicateIdsInOneResponseAreStoredOnce() = runBlocking {
        store.cacheMedicines(listOf(medicine, medicine.copy(name = "Same id")))
        assertEquals(1, db.medicines().all().first().size)
    }

    @Test fun unsavingANeverSyncedFavouriteLeavesNoTrace() = runBlocking {
        store.setSaved(medicine, true)
        store.setSaved(medicine, false)
        assertTrue(db.medicines().saved().first().isEmpty())
        assertEquals(null, db.favorites().byMedicine("fda-1"))
        assertTrue(db.sync().operations().none { it.entityType == SyncEntity.FAVORITE })
    }

    @Test fun localSearchFindsIngredientAndEscapesWildcards() = runBlocking {
        store.cacheMedicines(listOf(medicine, medicine.copy(id = "fda-2", name = "100% Other", generic = "otherine", ingredients = "Otherine")))
        assertEquals(listOf("fda-1"), store.searchLocal("examplium").map { it.id })
        assertEquals(listOf("fda-2"), store.searchLocal("100%").map { it.id })
        assertTrue(store.searchLocal("%").map { it.id } == listOf("fda-2"))
        assertTrue(store.searchLocal("  ").isEmpty())
    }

    @Test fun enablingSyncQueuesOldRecordsOnce() = runBlocking {
        store.saveSchedule(medicine, daily)
        db.sync().clearOutbox()
        store.enqueueUnsynced()
        store.enqueueUnsynced()
        assertEquals(listOf(SyncEntity.MEDICINE, SyncEntity.SCHEDULE), db.sync().operations().map { it.entityType })
    }
}
