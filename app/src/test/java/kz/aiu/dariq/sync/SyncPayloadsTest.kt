package kz.aiu.dariq.sync

import com.google.gson.Gson
import com.google.gson.JsonParser
import kz.aiu.dariq.data.DoseLog
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.domain.Weekdays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant

/** Fixtures mirror docs/BACKEND_SYNC.md on feature/sayan-backend-sync (synthetic data only). */
class SyncPayloadsTest {
    private val medicineSyncId = "93f37a2a-62f8-47c1-8933-e2cc986174aa"
    private val scheduleId = "a11ca360-a6e8-43ea-919c-72ecb77d8e1b"

    @Test fun scheduleMatchesContractExample() {
        val schedule = Schedule(id = scheduleId, medicineId = "fda-synth-001", dosage = " Тестовая запись ", hour = 9, minute = 0,
            weekdays = Weekdays.toMask(setOf(DayOfWeek.MONDAY)), startDate = "2026-12-21", zoneId = "Asia/Almaty")
        val expected = JsonParser.parseString("""{"medicineId":"$medicineSyncId","dosageText":"Тестовая запись","hour":9,
            "minute":0,"weekdays":[1],"startDate":"2026-12-21","endDate":null,"enabled":true,"zoneId":"Asia/Almaty"}""")
        assertEquals(expected, SyncPayloads.schedule(schedule, medicineSyncId))
    }

    @Test fun scheduleRoundTripsThroughServerChange() {
        val schedule = Schedule(id = scheduleId, medicineId = "x", dosage = "1 капсула", hour = 21, minute = 30,
            weekdays = Weekdays.toMask(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY)), startDate = "2026-12-01",
            endDate = "2027-01-31", zoneId = "Asia/Almaty", enabled = false)
        val remote = SyncPayloads.readSchedule(SyncPayloads.schedule(schedule, medicineSyncId))!!
        assertEquals(medicineSyncId, remote.medicineSyncId)
        assertEquals(schedule.weekdays, remote.weekdayMask)
        assertEquals("2027-01-31", remote.endDate)
        assertFalse(remote.enabled)
    }

    @Test fun doseLogUsesUtcRfc3339AndCanonicalStatus() {
        val at = Instant.parse("2026-12-22T04:00:00Z").toEpochMilli()
        val log = DoseLog(id = "33333333-3333-4333-8333-333333333333", scheduleId = scheduleId, scheduledAt = at,
            status = "taken", actualTakenAt = Instant.parse("2026-12-22T04:03:00Z").toEpochMilli())
        val json = SyncPayloads.doseLog(log)
        assertEquals("2026-12-22T04:00:00Z", json["scheduledAt"].asString)
        assertEquals("2026-12-22T04:03:00Z", json["actualTakenAt"].asString)
        assertEquals("taken", json["status"].asString)
        val skipped = SyncPayloads.doseLog(log.copy(status = "skipped", actualTakenAt = null))
        assertFalse(skipped.has("actualTakenAt"))
        assertEquals(at, SyncPayloads.readDoseLog(json)!!.scheduledAt)
    }

    @Test fun medicineIsCutToServerLimitsWithoutInventingText() {
        val long = "Ж".repeat(9000)
        val medicine = Medicine("fda-synth-001", "Example Relief", "SyntheticCompound", "", "", long, "", "")
        val json = SyncPayloads.medicine(medicine)
        assertEquals("fda-synth-001", json["sourceMedicineId"].asString)
        assertEquals(8000, json["indications"].asString.length)
        assertEquals("", json["warnings"].asString)
        assertEquals("OPEN_FDA", json["source"].asString)
        assertEquals(setOf("sourceMedicineId", "source", "name", "generic", "manufacturer", "form", "registrationNumber",
            "country", "registrationExpiryDate", "registrationStatus", "ingredients", "indications", "warnings", "contraindications"), json.keySet())
    }

    @Test fun kazakhstanRegisterSourceSurvivesSyncRoundTrip() {
        val original = Medicine("kz:ЛП-123-KZ", "Example KZ", "Example INN", "Maker", "", "", "", "",
            source = kz.aiu.dariq.data.MedicineSource.KAZAKHSTAN_REGISTER, form = "tablets",
            registrationNumber = "ЛП-123-KZ", country = "KAZAKHSTAN", registrationExpiryDate = "20300101",
            registrationStatus = "active")
        val restored = SyncPayloads.readMedicine(SyncPayloads.medicine(original))!!
        assertEquals(original.source, restored.source)
        assertEquals(original.form, restored.form)
        assertEquals(original.registrationNumber, restored.registrationNumber)
        assertEquals(original.country, restored.country)
        assertEquals(original.registrationExpiryDate, restored.registrationExpiryDate)
        assertEquals(original.registrationStatus, restored.registrationStatus)
    }

    @Test fun requestOmitsNullFieldsForStrictDecoder() {
        val body = Gson().toJson(SyncRequestDto(listOf(OperationDto("op", "schedule", scheduleId, 2, deleted = true))))
        assertFalse(body.contains("payload"))
        assertTrue(body.contains("\"baseVersion\":2"))
        val consent = Gson().toJson(ConsentUpdateDto(false))
        assertEquals("""{"enabled":false}""", consent)
    }

    @Test fun conflictResponseParses() {
        val text = """{"results":[{"operationId":"44444444-4444-4444-8444-444444444444","entityType":"schedule",
            "entityId":"$scheduleId","status":"conflict","code":"VERSION_CONFLICT","error":"version conflict",
            "serverVersion":2,"serverDeleted":false,"serverPayload":{"medicineId":"$medicineSyncId","dosageText":"Updated by device 1",
            "hour":9,"minute":30,"weekdays":[1,3],"startDate":"2026-12-21","endDate":null,"enabled":true,"zoneId":"Asia/Almaty"}}]}"""
        val result = Gson().fromJson(text, SyncResponseDto::class.java).results!!.single()
        assertEquals(OperationStatus.CONFLICT, result.status)
        assertEquals(2L, result.serverVersion)
        assertEquals(30, SyncPayloads.readSchedule(result.serverPayload)!!.minute)
        assertNull(result.version)
    }

    @Test fun brokenRemotePayloadIsIgnored() {
        assertNull(SyncPayloads.readSchedule(JsonParser.parseString("""{"hour":9}""")))
        assertNull(SyncPayloads.readDoseLog(JsonParser.parseString("""{"scheduledAt":"yesterday"}""")))
        assertNull(SyncPayloads.readMedicine(null))
    }
}
