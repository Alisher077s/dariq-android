package kz.aiu.dariq.sync

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.LocalStore
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.ScheduleInput
import kz.aiu.dariq.data.SyncEntity
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.domain.Weekdays
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Two phones of one account (and a second account) against [FakeSyncServer]. */
@RunWith(AndroidJUnit4::class)
class SyncEngineTest {
    private val zone = ZoneId.of("Asia/Almaty")
    private val now = LocalDateTime.parse("2026-12-23T09:30").atZone(zone).toInstant()
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val server = FakeSyncServer()
    private val devices = mutableListOf<DariqDatabase>()
    private val medicine = Medicine("fda-synth-001", "Example Relief", "SyntheticCompound", "", "", "", "", "")
    private val daily = ScheduleInput("Тестовая запись", 9, 0, Weekdays.ALL, LocalDate.parse("2026-12-21"), null, zone.id)

    private inner class Device(token: String?) {
        val db = DariqDatabase.build(InstrumentationRegistry.getInstrumentation().targetContext, null).also { devices += it }
        val store = LocalStore(db, clock)
        val engine = SyncEngine(db, SyncApi(server.service(token ?: "none")) { token }, clock)
        suspend fun schedules() = db.schedules().rows().first()
        suspend fun outbox() = db.sync().operations()
    }

    @After fun close() = devices.forEach { it.close() }

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test fun scheduleCreatedOnlineAppearsOnSecondDevice() = runBlocking {
        val a = Device("alice"); val b = Device("alice")
        val created = a.store.saveSchedule(medicine, daily)
        a.engine.run()
        assertTrue(a.outbox().isEmpty())
        assertEquals(1L, a.db.schedules().schedule(created.id)!!.serverVersion)

        b.engine.run()
        val received = b.schedules().single()
        assertEquals(created.id, received.schedule.id)
        assertEquals("Example Relief", received.medicineName)
        assertEquals("Тестовая запись", received.schedule.dosage)
        assertEquals(a.db.medicines().medicine("fda-synth-001")!!.syncId, b.db.medicines().medicine("fda-synth-001")!!.syncId)
    }

    @Test fun offlineChangeStaysQueuedAndIsSentLater() = runBlocking {
        val a = Device("alice")
        server.offline = true
        a.store.saveSchedule(medicine, daily)
        try { a.engine.run(); fail("expected transient failure") } catch (_: SyncFailure.Transient) { }
        assertEquals(2, a.outbox().size)
        server.offline = false
        a.engine.run()
        assertTrue(a.outbox().isEmpty())
        assertEquals(1, server.count("alice", SyncEntity.SCHEDULE))
    }

    @Test fun lostResponseIsRetriedWithoutDuplicates() = runBlocking {
        val a = Device("alice")
        a.store.saveSchedule(medicine, daily)
        server.loseNextResponse = true
        try { a.engine.run(); fail("expected transient failure") } catch (_: SyncFailure.Transient) { }
        val frozen = a.outbox()
        assertTrue(frozen.all { it.frozen })
        a.engine.run()
        assertTrue(a.outbox().isEmpty())
        assertEquals(1, server.count("alice", SyncEntity.SCHEDULE))
        assertEquals(1, server.count("alice", SyncEntity.MEDICINE))
        assertEquals(2, server.pushCalls)
    }

    @Test fun editsOnTwoDevicesProduceConflictAndKeepLocalWins() = runBlocking {
        val a = Device("alice"); val b = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.engine.run(); b.engine.run()
        a.store.saveSchedule(medicine, daily.copy(hour = 10), id); a.engine.run()
        b.store.saveSchedule(medicine, daily.copy(hour = 11), id); b.engine.run()

        val conflict = b.db.sync().conflicts().first().single()
        assertEquals(2L, conflict.serverVersion)
        assertEquals(11, b.db.schedules().schedule(id)!!.hour) // local edit is not overwritten
        assertEquals(1, b.engine.run().let { b.db.sync().conflicts().first().size }) // still waiting for the user

        b.engine.resolve(id, Resolution.KEEP_LOCAL)
        b.engine.run()
        assertEquals(3L to false, server.record("alice", SyncEntity.SCHEDULE, id))
        a.engine.run()
        assertEquals(11, a.db.schedules().schedule(id)!!.hour)
    }

    @Test fun keepServerReplacesLocalEdit() = runBlocking {
        val a = Device("alice"); val b = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.engine.run(); b.engine.run()
        a.store.saveSchedule(medicine, daily.copy(hour = 10), id); a.engine.run()
        b.store.saveSchedule(medicine, daily.copy(hour = 11), id); b.engine.run()
        b.engine.resolve(id, Resolution.KEEP_SERVER)
        assertEquals(10, b.db.schedules().schedule(id)!!.hour)
        assertEquals(2L, b.db.schedules().schedule(id)!!.serverVersion)
        assertTrue(b.outbox().isEmpty())
        assertTrue(b.db.sync().conflicts().first().isEmpty())
    }

    @Test fun remoteDeletionDoesNotEraseUnsentLocalEdit() = runBlocking {
        val a = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.engine.run()
        server.editFromOtherDevice("alice", SyncEntity.SCHEDULE, id, null, deleted = true)
        a.store.saveSchedule(medicine, daily.copy(hour = 12), id)
        a.engine.run()
        val schedule = a.db.schedules().schedule(id)!!
        assertFalse(schedule.archived)
        assertEquals(12, schedule.hour)
        assertTrue(a.db.sync().conflicts().first().single().serverDeleted)
    }

    @Test fun remoteDeletionArchivesWhenNothingIsPending() = runBlocking {
        val a = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.store.markDose(id, at("2026-12-23T09:00"), DoseStatus.TAKEN)
        a.engine.run()
        server.editFromOtherDevice("alice", SyncEntity.SCHEDULE, id, null, deleted = true)
        val report = a.engine.run()
        assertTrue(a.db.schedules().schedule(id)!!.archived)
        assertTrue(id in report.touchedSchedules)
        assertEquals(1, a.db.doseLogs().all().first().size) // history survives
    }

    @Test fun doseMarkReachesServerOnceEvenIfBothPhonesMarkIt() = runBlocking {
        val a = Device("alice"); val b = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.engine.run(); b.engine.run()
        a.store.markDose(id, at("2026-12-23T09:00"), DoseStatus.TAKEN)
        b.store.markDose(id, at("2026-12-23T09:00"), DoseStatus.SKIPPED)
        a.engine.run(); b.engine.run()
        assertEquals(1, server.count("alice", SyncEntity.DOSE_LOG))
        val onB = b.db.doseLogs().all().first().single()
        assertEquals("taken", onB.status) // first mark on the server wins, the duplicate is not kept
        assertTrue(b.outbox().isEmpty())
    }

    @Test fun sameLabelSavedOnTwoPhonesIsAdoptedNotDuplicated() = runBlocking {
        val a = Device("alice"); val b = Device("alice")
        a.store.setSaved(medicine, true); a.engine.run()
        b.store.setSaved(medicine, true); b.engine.run()
        assertEquals(1, server.count("alice", SyncEntity.MEDICINE))
        assertEquals(1, server.count("alice", SyncEntity.FAVORITE))
        assertEquals(emptyList<String>(), b.outbox().map { "${it.entityType}:${it.state}:${it.lastError}" })
        assertEquals(a.db.medicines().medicine(medicine.id)!!.syncId, b.db.medicines().medicine(medicine.id)!!.syncId)
        assertEquals(listOf(medicine.id), b.db.medicines().saved().first().map { it.id })
    }

    @Test fun pagesAreFollowedAndCursorIsKept() = runBlocking {
        val a = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.engine.run()
        val start = LocalDate.parse("2026-01-01")
        repeat(150) { day ->
            val scheduled = start.plusDays(day.toLong()).atTime(9, 0).atZone(zone).toInstant()
            server.editFromOtherDevice("alice", SyncEntity.DOSE_LOG, java.util.UUID.randomUUID().toString(),
                FakeSyncServer.json("""{"scheduleId":"$id","scheduledAt":"$scheduled","status":"taken"}"""))
        }
        val report = a.engine.run()
        assertEquals(150, report.pulled)
        assertEquals(150, a.db.doseLogs().all().first().size)
        assertTrue(a.db.sync().meta(SyncKeys.CURSOR)!!.isNotEmpty())
        assertEquals(0, a.engine.run().pulled) // nothing is applied twice
    }

    @Test fun expiredCursorTriggersFullReload() = runBlocking {
        val a = Device("alice")
        a.store.saveSchedule(medicine, daily)
        a.engine.run()
        server.expireCursors("alice")
        val other = Device("alice")
        other.store.saveSchedule(medicine.copy(id = "fda-synth-002", name = "Second"), daily.copy(hour = 20))
        other.engine.run()
        server.expireCursors("alice")
        a.engine.run()
        assertEquals(2, a.schedules().size)
    }

    @Test fun accountsNeverSeeEachOthersData() = runBlocking {
        val alice = Device("alice"); val bob = Device("bob")
        alice.store.saveSchedule(medicine, daily); alice.engine.run()
        bob.engine.run()
        assertTrue(bob.schedules().isEmpty())
        assertEquals(0, server.count("bob", SyncEntity.SCHEDULE))
    }

    @Test fun expiredSessionKeepsQueue() = runBlocking {
        val signedOut = Device(null)
        signedOut.store.saveSchedule(medicine, daily)
        try { signedOut.engine.run(); fail("expected session failure") } catch (_: SyncFailure.SessionExpired) { }
        assertEquals(2, signedOut.outbox().size)
    }

    @Test fun lostConflictSnapshotIsRetriedWithNewOperationId() = runBlocking {
        val a = Device("alice"); val b = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.engine.run(); b.engine.run()
        a.store.saveSchedule(medicine, daily.copy(hour = 10), id); a.engine.run()
        b.store.saveSchedule(medicine, daily.copy(hour = 11), id)
        server.loseNextResponse = true // conflict stored on the server, answer lost
        try { b.engine.run(); fail("expected transient failure") } catch (_: SyncFailure.Transient) { }
        val firstId = b.outbox().single().operationId
        server.conflictSnapshotsLost = true
        b.engine.run()
        val conflict = b.db.sync().conflicts().first().single()
        assertEquals(2L, conflict.serverVersion)
        assertTrue(b.outbox().single().operationId != firstId)
        assertEquals(11, b.db.schedules().schedule(id)!!.hour)
    }

    @Test fun deletingNeverSentScheduleSendsNothing() = runBlocking {
        val a = Device("alice")
        val id = a.store.saveSchedule(medicine, daily).id
        a.store.archive(id)
        a.engine.run()
        assertTrue(a.outbox().isEmpty())
        assertEquals(0, server.count("alice", SyncEntity.SCHEDULE))
    }
}
