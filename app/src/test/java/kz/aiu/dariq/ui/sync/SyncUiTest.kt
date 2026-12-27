package kz.aiu.dariq.ui.sync

import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.SyncConflict
import kz.aiu.dariq.data.SyncEntity
import kz.aiu.dariq.domain.Weekdays
import kz.aiu.dariq.sync.SyncPayloads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class SyncUiTest {
    private fun schedule(hour: Int, days: Set<DayOfWeek> = Weekdays.ALL, end: String? = null, enabled: Boolean = true) =
        SyncPayloads.schedule(Schedule(id = "s1", medicineId = "m1", dosage = "Тестовая запись", hour = hour, minute = 30,
            weekdays = Weekdays.toMask(days), startDate = "2026-12-01", endDate = end, zoneId = "Asia/Almaty",
            enabled = enabled), "server-m1").toString()

    private fun conflict(type: String, local: String?, server: String?, localDeleted: Boolean = false, serverDeleted: Boolean = false) =
        SyncConflict(entityId = "e1", entityType = type, operationSeq = 1, localPayload = local, localDeleted = localDeleted,
            serverVersion = 2, serverDeleted = serverDeleted, serverPayload = server)

    @Test fun scheduleConflictListsOnlyChangedFields() {
        val view = SyncUi.compare(conflict(SyncEntity.SCHEDULE, schedule(8), schedule(9, setOf(DayOfWeek.MONDAY))))
        assertTrue(view.readable)
        assertEquals(listOf(ConflictField.TIME, ConflictField.WEEKDAYS), view.changedRows.map { it.field })
        val time = view.changedRows.first()
        assertEquals(FieldValue.Time(8, 30), time.local)
        assertEquals(FieldValue.Time(9, 30), time.server)
    }

    @Test fun openEndedAndDisabledAreTyped() {
        val view = SyncUi.compare(conflict(SyncEntity.SCHEDULE, schedule(8), schedule(8, end = "2026-12-31", enabled = false)))
        val byField = view.changedRows.associateBy { it.field }
        assertEquals(FieldValue.Open, byField.getValue(ConflictField.END).local)
        assertEquals(FieldValue.Date("2026-12-31"), byField.getValue(ConflictField.END).server)
        assertEquals(FieldValue.Flag(false), byField.getValue(ConflictField.ENABLED).server)
    }

    @Test fun deletedSideHasNoFields() {
        val view = SyncUi.compare(conflict(SyncEntity.SCHEDULE, null, schedule(8), localDeleted = true))
        assertTrue(view.localDeleted)
        assertTrue(view.readable)
        assertTrue(view.rows.all { it.local == FieldValue.None })
    }

    @Test fun doseLogShowsStatusAndMarkTime() {
        val local = """{"scheduleId":"s1","scheduledAt":"2026-12-24T03:00:00Z","actualTakenAt":"2026-12-24T03:05:00Z","status":"taken"}"""
        val server = """{"scheduleId":"s1","scheduledAt":"2026-12-24T03:00:00Z","status":"skipped"}"""
        val view = SyncUi.compare(conflict(SyncEntity.DOSE_LOG, local, server))
        assertEquals(listOf(ConflictField.STATUS, ConflictField.TAKEN_AT), view.changedRows.map { it.field })
        assertEquals(FieldValue.None, view.changedRows.last().server)
    }

    @Test fun brokenPayloadIsUnreadableNotACrash() {
        val view = SyncUi.compare(conflict(SyncEntity.SCHEDULE, "{not json", schedule(8)))
        assertFalse(view.readable)
    }

    @Test fun identicalPayloadsHaveNoChangedRows() {
        val view = SyncUi.compare(conflict(SyncEntity.SCHEDULE, schedule(8), schedule(8)))
        assertTrue(view.changedRows.isEmpty())
        assertEquals(6, view.rows.size)
    }
}
