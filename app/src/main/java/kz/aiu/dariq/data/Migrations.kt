package kz.aiu.dariq.data

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

object Migrations {
    /** Version 2 -> 3 only adds where and when a label came from; every existing row is kept. */
    val v2to3 = object : Migration(2, 3) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE medicines ADD COLUMN labelDate TEXT NOT NULL DEFAULT ''")
            connection.execSQL("ALTER TABLE medicines ADD COLUMN route TEXT NOT NULL DEFAULT ''")
            connection.execSQL("ALTER TABLE medicines ADD COLUMN fetchedAt INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** Version 3 -> 4 records the source and dosage form without reclassifying existing labels. */
    val v3to4 = object : Migration(3, 4) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE medicines ADD COLUMN source TEXT NOT NULL DEFAULT 'OPEN_FDA'")
            connection.execSQL("ALTER TABLE medicines ADD COLUMN form TEXT NOT NULL DEFAULT ''")
            connection.execSQL("ALTER TABLE medicines ADD COLUMN registrationNumber TEXT NOT NULL DEFAULT ''")
            connection.execSQL("ALTER TABLE medicines ADD COLUMN country TEXT NOT NULL DEFAULT ''")
            connection.execSQL("ALTER TABLE medicines ADD COLUMN registrationExpiryDate TEXT NOT NULL DEFAULT ''")
            connection.execSQL("ALTER TABLE medicines ADD COLUMN registrationStatus TEXT NOT NULL DEFAULT ''")
        }
    }

    /** Random version-4 UUID in SQLite, evaluated once per row. */
    internal const val UUID_SQL = "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || " +
        "substr(lower(hex(randomblob(2))), 2) || '-' || substr('89ab', 1 + (abs(random()) % 4), 1) || " +
        "substr(lower(hex(randomblob(2))), 2) || '-' || lower(hex(randomblob(6)))"

    private val zonePattern = Regex("[A-Za-z0-9_+\\-/]{1,64}")

    /**
     * Version 1 -> 2 without losing user data:
     * - numeric schedule and dose log ids become UUIDs; dose_logs follow their schedules through a mapping table;
     * - schedules get weekdays (every day, as before), a start date, the device zone and an archive flag;
     * - `saved = 1` medicines become favourites; medicines get a sync UUID;
     * - dose statuses move from Russian labels to the canonical `taken` / `skipped`;
     * - dose_logs lose ON DELETE CASCADE, so deleting a schedule no longer erases history;
     * - empty sync tables are created. Nothing is queued: data leaves the phone only after consent.
     *
     * Old tables are renamed first and dropped child-first, so no step violates a foreign key
     * even when Room has foreign key enforcement on.
     */
    fun v1to2(deviceZone: String): Migration {
        require(zonePattern.matches(deviceZone)) { "Unexpected zone id" }
        return object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                val now = System.currentTimeMillis()
                fun sql(statement: String) = connection.execSQL(statement)

                sql("ALTER TABLE dose_logs RENAME TO dose_logs_v1")
                sql("ALTER TABLE schedules RENAME TO schedules_v1")
                sql("ALTER TABLE medicines RENAME TO medicines_v1")

                sql("CREATE TABLE IF NOT EXISTS `medicines` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `generic` TEXT NOT NULL, " +
                    "`manufacturer` TEXT NOT NULL, `ingredients` TEXT NOT NULL, `indications` TEXT NOT NULL, `warnings` TEXT NOT NULL, " +
                    "`contraindications` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, `syncId` TEXT NOT NULL, " +
                    "`serverVersion` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                sql("INSERT INTO medicines (id, name, generic, manufacturer, ingredients, indications, warnings, contraindications, " +
                    "updatedAt, syncId, serverVersion) SELECT id, name, generic, manufacturer, ingredients, indications, warnings, " +
                    "contraindications, updatedAt, $UUID_SQL, 0 FROM medicines_v1")

                sql("CREATE TABLE IF NOT EXISTS `favorites` (`syncId` TEXT NOT NULL, `medicineId` TEXT NOT NULL, " +
                    "`deleted` INTEGER NOT NULL, `serverVersion` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`syncId`), " +
                    "FOREIGN KEY(`medicineId`) REFERENCES `medicines`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )")
                sql("INSERT INTO favorites (syncId, medicineId, deleted, serverVersion, updatedAt) " +
                    "SELECT $UUID_SQL, id, 0, 0, $now FROM medicines_v1 WHERE saved = 1")

                sql("CREATE TEMP TABLE schedule_ids (oldId INTEGER PRIMARY KEY NOT NULL, newId TEXT NOT NULL)")
                sql("INSERT INTO schedule_ids (oldId, newId) SELECT id, $UUID_SQL FROM schedules_v1")
                sql("CREATE TABLE IF NOT EXISTS `schedules` (`id` TEXT NOT NULL, `medicineId` TEXT NOT NULL, `dosage` TEXT NOT NULL, " +
                    "`hour` INTEGER NOT NULL, `minute` INTEGER NOT NULL, `weekdays` INTEGER NOT NULL, `startDate` TEXT NOT NULL, " +
                    "`endDate` TEXT, `zoneId` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `archived` INTEGER NOT NULL, " +
                    "`serverVersion` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`medicineId`) REFERENCES `medicines`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )")
                // Start date: the day of the first marked intake if any, otherwise the day of the upgrade.
                sql("INSERT INTO schedules (id, medicineId, dosage, hour, minute, weekdays, startDate, endDate, zoneId, enabled, " +
                    "archived, serverVersion, updatedAt) SELECT m.newId, s.medicineId, s.dosage, s.hour, s.minute, 127, " +
                    "COALESCE((SELECT date(MIN(d.scheduledAt) / 1000, 'unixepoch', 'localtime') FROM dose_logs_v1 d " +
                    "WHERE d.scheduleId = s.id), date('now', 'localtime')), NULL, '$deviceZone', s.enabled, 0, 0, $now " +
                    "FROM schedules_v1 s JOIN schedule_ids m ON m.oldId = s.id")

                sql("CREATE TABLE IF NOT EXISTS `dose_logs` (`id` TEXT NOT NULL, `scheduleId` TEXT NOT NULL, " +
                    "`scheduledAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `actualTakenAt` INTEGER, `recordedAt` INTEGER NOT NULL, " +
                    "`serverVersion` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`scheduleId`) REFERENCES `schedules`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )")
                // Version 1 only wrote these two labels. The time of the tap is the best known intake time.
                sql("INSERT INTO dose_logs (id, scheduleId, scheduledAt, status, actualTakenAt, recordedAt, serverVersion, updatedAt) " +
                    "SELECT $UUID_SQL, m.newId, d.scheduledAt, CASE d.status WHEN 'Принято' THEN 'taken' ELSE 'skipped' END, " +
                    "CASE d.status WHEN 'Принято' THEN d.recordedAt ELSE NULL END, d.recordedAt, 0, d.recordedAt " +
                    "FROM dose_logs_v1 d JOIN schedule_ids m ON m.oldId = d.scheduleId")

                sql("DROP TABLE dose_logs_v1")
                sql("DROP TABLE schedules_v1")
                sql("DROP TABLE medicines_v1")
                sql("DROP TABLE schedule_ids")

                sql("CREATE UNIQUE INDEX IF NOT EXISTS `index_medicines_syncId` ON `medicines` (`syncId`)")
                sql("CREATE UNIQUE INDEX IF NOT EXISTS `index_favorites_medicineId` ON `favorites` (`medicineId`)")
                sql("CREATE INDEX IF NOT EXISTS `index_schedules_medicineId` ON `schedules` (`medicineId`)")
                sql("CREATE INDEX IF NOT EXISTS `index_schedules_archived` ON `schedules` (`archived`)")
                sql("CREATE UNIQUE INDEX IF NOT EXISTS `index_dose_logs_scheduleId_scheduledAt` ON `dose_logs` (`scheduleId`, `scheduledAt`)")
                sql("CREATE INDEX IF NOT EXISTS `index_dose_logs_scheduledAt` ON `dose_logs` (`scheduledAt`)")

                sql("CREATE TABLE IF NOT EXISTS `sync_outbox` (`seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`operationId` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `deleted` INTEGER NOT NULL, " +
                    "`baseVersion` INTEGER, `payload` TEXT, `state` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`attempts` INTEGER NOT NULL, `lastError` TEXT)")
                sql("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_outbox_operationId` ON `sync_outbox` (`operationId`)")
                sql("CREATE INDEX IF NOT EXISTS `index_sync_outbox_entityType_entityId` ON `sync_outbox` (`entityType`, `entityId`)")
                sql("CREATE TABLE IF NOT EXISTS `sync_conflicts` (`entityId` TEXT NOT NULL, `entityType` TEXT NOT NULL, " +
                    "`operationSeq` INTEGER NOT NULL, `localPayload` TEXT, `localDeleted` INTEGER NOT NULL, " +
                    "`serverVersion` INTEGER NOT NULL, `serverDeleted` INTEGER NOT NULL, `serverPayload` TEXT, " +
                    "`detectedAt` INTEGER NOT NULL, PRIMARY KEY(`entityId`))")
                sql("CREATE TABLE IF NOT EXISTS `sync_meta` (`key` TEXT NOT NULL, `value` TEXT, PRIMARY KEY(`key`))")
            }
        }
    }
}
