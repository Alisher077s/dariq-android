package kz.aiu.dariq.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), DariqDatabase::class.java)

    @After fun cleanUp() { context.deleteDatabase(name) }

    private fun medicine(id: String, name: String, saved: Boolean) = ContentValues().apply {
        put("id", id); put("name", name); put("generic", "generic"); put("manufacturer", "maker")
        put("ingredients", "ingredient"); put("indications", "i"); put("warnings", "w"); put("contraindications", "c")
        put("saved", if (saved) 1 else 0); put("updatedAt", 1_700_000_000_000)
    }

    @Test fun upgradeFromVersion1KeepsEveryRecordAndLink() {
        val firstMark = Instant.parse("2026-12-10T04:00:00Z").toEpochMilli()
        helper.createDatabase(name, 1).apply {
            insert("medicines", SQLiteDatabase.CONFLICT_FAIL, medicine("fda-1", "Example Relief", saved = true))
            insert("medicines", SQLiteDatabase.CONFLICT_FAIL, medicine("fda-2", "Cached Only", saved = false))
            insert("schedules", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("id", 7); put("medicineId", "fda-1"); put("dosage", "1 таблетка"); put("hour", 9); put("minute", 0); put("enabled", 1) })
            insert("schedules", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("id", 8); put("medicineId", "fda-1"); put("dosage", "вечер"); put("hour", 21); put("minute", 30); put("enabled", 0) })
            insert("dose_logs", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("scheduleId", 7); put("scheduledAt", firstMark); put("status", "Принято"); put("recordedAt", firstMark + 60_000) })
            insert("dose_logs", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("scheduleId", 7); put("scheduledAt", firstMark + 86_400_000); put("status", "Пропущено"); put("recordedAt", firstMark + 86_500_000) })
            close()
        }

        // Validates the migrated schema against schemas/.../2.json.
        helper.runMigrationsAndValidate(name, 2, true, Migrations.v1to2("Asia/Almaty")).close()

        val db = Room.databaseBuilder(context, DariqDatabase::class.java, name)
            .addMigrations(Migrations.v1to2("Asia/Almaty"), Migrations.v2to3, Migrations.v3to4).build()
        try {
            runBlocking {
                assertEquals(listOf("fda-1"), db.medicines().saved().first().map { it.id })
                val medicines = db.medicines().all().first()
                assertEquals(2, medicines.size)
                assertEquals(2, medicines.map { it.syncId }.toSet().size)
                medicines.forEach { assertTrue(it.syncId.matches(UUID)); assertEquals(0L, it.serverVersion) }

                val rows = db.schedules().rows().first()
                assertEquals(listOf(9, 21), rows.map { it.schedule.hour })
                rows.forEach {
                    assertTrue(it.schedule.id.matches(UUID))
                    assertEquals(127, it.schedule.weekdays)
                    assertEquals("Asia/Almaty", it.schedule.zoneId)
                    assertEquals("Example Relief", it.medicineName)
                }
                val morning = rows.first { it.schedule.hour == 9 }.schedule
                assertEquals(false, rows.first { it.schedule.hour == 21 }.schedule.enabled)
                assertEquals(Instant.ofEpochMilli(firstMark).atZone(ZoneId.systemDefault()).toLocalDate().toString(), morning.startDate)

                val logs = db.doseLogs().all().first()
                assertEquals(2, logs.size)
                logs.forEach { assertEquals(morning.id, it.scheduleId); assertTrue(it.id.matches(UUID)) }
                assertEquals(setOf("taken", "skipped"), logs.map { it.status }.toSet())
                assertEquals(firstMark + 60_000, logs.first { it.status == "taken" }.actualTakenAt)
                assertNull(logs.first { it.status == "skipped" }.actualTakenAt)
                assertTrue(db.sync().operations().isEmpty()) // nothing leaves the phone without consent
            }
        } finally { db.close() }
    }

    @Test fun upgradeFromVersion2KeepsMedicinesAndAddsEmptySourceDates() {
        helper.createDatabase(name, 2).apply {
            insert("medicines", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("id", "fda-1"); put("name", "Example Relief"); put("generic", "generic"); put("manufacturer", "maker")
                put("ingredients", "ingredient"); put("indications", "i"); put("warnings", "w"); put("contraindications", "c")
                put("updatedAt", 1_700_000_000_000); put("syncId", "sync-1"); put("serverVersion", 4)
            })
            insert("favorites", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("syncId", "fav-1"); put("medicineId", "fda-1"); put("deleted", 0); put("serverVersion", 2); put("updatedAt", 1)
            })
            close()
        }
        helper.runMigrationsAndValidate(name, 3, true, Migrations.v2to3).close()
        val db = Room.databaseBuilder(context, DariqDatabase::class.java, name).addMigrations(Migrations.v2to3, Migrations.v3to4).build()
        try {
            runBlocking {
                val kept = db.medicines().saved().first().single()
                assertEquals("Example Relief", kept.name)
                assertEquals("sync-1", kept.syncId)
                assertEquals(4L, kept.serverVersion)
                assertEquals("", kept.labelDate)
                assertEquals("", kept.route)
                assertEquals(0L, kept.fetchedAt)
                assertEquals(MedicineSource.OPEN_FDA, kept.source)
                assertEquals("", kept.form)
                assertEquals("", kept.registrationNumber)
                assertEquals("", kept.country)
                assertEquals("", kept.registrationExpiryDate)
                assertEquals("", kept.registrationStatus)
            }
        } finally { db.close() }
    }

    @Test fun upgradeFromVersion3KeepsRecordsAndAddsSourceAndForm() {
        helper.createDatabase(name, 3).apply {
            insert("medicines", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("id", "fda-3"); put("name", "Existing label"); put("generic", "generic"); put("manufacturer", "maker")
                put("ingredients", "ingredient"); put("indications", "i"); put("warnings", "w"); put("contraindications", "c")
                put("updatedAt", 1_700_000_000_000); put("syncId", "sync-3"); put("serverVersion", 1)
                put("labelDate", "20260101"); put("route", "oral"); put("fetchedAt", 1_700_000_000_000)
            })
            close()
        }
        helper.runMigrationsAndValidate(name, 4, true, Migrations.v3to4).close()
        val db = Room.databaseBuilder(context, DariqDatabase::class.java, name).addMigrations(Migrations.v3to4).build()
        try {
            runBlocking {
                val kept = db.medicines().medicine("fda-3")!!
                assertEquals(MedicineSource.OPEN_FDA, kept.source)
                assertEquals("", kept.form)
                assertEquals("", kept.registrationNumber)
                assertEquals("", kept.country)
                assertEquals("", kept.registrationExpiryDate)
                assertEquals("", kept.registrationStatus)
                assertEquals("20260101", kept.labelDate)
            }
        } finally { db.close() }
    }

    @Test fun emptyVersion1DatabaseMigrates() {
        helper.createDatabase(name, 1).close()
        helper.runMigrationsAndValidate(name, 2, true, Migrations.v1to2("UTC")).close()
    }

    @Test fun archivingAfterMigrationKeepsHistory() {
        helper.createDatabase(name, 1).apply {
            insert("medicines", SQLiteDatabase.CONFLICT_FAIL, medicine("fda-1", "Example", saved = false))
            insert("schedules", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("id", 1); put("medicineId", "fda-1"); put("dosage", "1"); put("hour", 8); put("minute", 0); put("enabled", 1) })
            insert("dose_logs", SQLiteDatabase.CONFLICT_FAIL, ContentValues().apply {
                put("scheduleId", 1); put("scheduledAt", 1_766_000_000_000); put("status", "Принято"); put("recordedAt", 1_766_000_000_000) })
            close()
        }
        val db = Room.databaseBuilder(context, DariqDatabase::class.java, name).addMigrations(Migrations.v1to2("UTC"), Migrations.v2to3, Migrations.v3to4).build()
        try {
            runBlocking {
                val schedule = db.schedules().rows().first().single().schedule
                LocalStore(db).archive(schedule.id)
                assertTrue(db.schedules().rows().first().isEmpty())
                assertEquals(1, db.doseLogs().all().first().size)
                assertNotEquals(null, db.schedules().schedule(schedule.id))
            }
        } finally { db.close() }
    }

    companion object {
        val UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
    }
}
