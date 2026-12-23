package kz.aiu.dariq.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicineDao {
    @Query("SELECT m.* FROM medicines m JOIN favorites f ON f.medicineId = m.id WHERE f.deleted = 0 ORDER BY m.name COLLATE NOCASE")
    fun saved(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines")
    fun all(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun medicine(id: String): Medicine?

    @Query("SELECT * FROM medicines WHERE syncId = :syncId")
    suspend fun bySyncId(syncId: String): Medicine?

    /** Offline search by brand, generic name or active ingredient; `\` escapes LIKE wildcards. */
    @Query("""SELECT * FROM medicines WHERE name LIKE '%' || :pattern || '%' ESCAPE '\'
        OR generic LIKE '%' || :pattern || '%' ESCAPE '\' OR ingredients LIKE '%' || :pattern || '%' ESCAPE '\'
        ORDER BY updatedAt DESC LIMIT 50""")
    suspend fun searchLocal(pattern: String): List<Medicine>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(medicine: Medicine): Long

    @Update
    suspend fun update(medicine: Medicine)

    @Query("UPDATE medicines SET serverVersion = :version WHERE id = :id")
    suspend fun setServerVersion(id: String, version: Long)

    /** Is the medicine part of the user's data (library or a schedule), so the server should know it? */
    @Query("""SELECT EXISTS(SELECT 1 FROM favorites WHERE medicineId = :id AND deleted = 0)
        OR EXISTS(SELECT 1 FROM schedules WHERE medicineId = :id)""")
    suspend fun isPersonal(id: String): Boolean

    @Query("SELECT * FROM medicines WHERE serverVersion = 0 AND (id IN (SELECT medicineId FROM favorites WHERE deleted = 0) OR id IN (SELECT medicineId FROM schedules))")
    suspend fun unsyncedPersonal(): List<Medicine>
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites WHERE medicineId = :medicineId")
    suspend fun byMedicine(medicineId: String): Favorite?

    @Query("SELECT * FROM favorites WHERE syncId = :syncId")
    suspend fun bySyncId(syncId: String): Favorite?

    @Upsert
    suspend fun upsert(favorite: Favorite)

    @Query("DELETE FROM favorites WHERE syncId = :syncId")
    suspend fun remove(syncId: String)

    @Query("UPDATE favorites SET serverVersion = :version WHERE syncId = :syncId")
    suspend fun setServerVersion(syncId: String, version: Long)

    @Query("SELECT * FROM favorites WHERE serverVersion = 0 AND deleted = 0")
    suspend fun unsynced(): List<Favorite>
}

@Dao
interface ScheduleDao {
    @Query("""SELECT schedules.*, medicines.name AS medicineName FROM schedules
        JOIN medicines ON medicines.id = schedules.medicineId
        WHERE archived = 0 ORDER BY hour, minute, medicines.name COLLATE NOCASE""")
    fun rows(): Flow<List<ScheduleRow>>

    /** Active and archived schedules, needed to name medicines in old history. */
    @Query("SELECT * FROM schedules")
    fun everything(): Flow<List<Schedule>>

    @Query("SELECT * FROM schedules WHERE id = :id")
    suspend fun schedule(id: String): Schedule?

    @Query("SELECT * FROM schedules WHERE enabled = 1 AND archived = 0")
    suspend fun active(): List<Schedule>

    @Upsert
    suspend fun upsert(schedule: Schedule)

    @Query("UPDATE schedules SET serverVersion = :version WHERE id = :id")
    suspend fun setServerVersion(id: String, version: Long)

    @Query("SELECT * FROM schedules WHERE serverVersion = 0 AND archived = 0")
    suspend fun unsynced(): List<Schedule>
}

@Dao
interface DoseLogDao {
    /** Returns -1 when this intake already has a mark. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(log: DoseLog): Long

    @Upsert
    suspend fun upsert(log: DoseLog)

    @Query("SELECT * FROM dose_logs WHERE scheduleId = :scheduleId AND scheduledAt = :scheduledAt")
    suspend fun forIntake(scheduleId: String, scheduledAt: Long): DoseLog?

    @Query("SELECT * FROM dose_logs WHERE id = :id")
    suspend fun log(id: String): DoseLog?

    @Query("SELECT * FROM dose_logs ORDER BY scheduledAt DESC")
    fun all(): Flow<List<DoseLog>>

    @Query("SELECT * FROM dose_logs WHERE scheduledAt >= :from AND scheduledAt < :until ORDER BY scheduledAt DESC")
    fun between(from: Long, until: Long): Flow<List<DoseLog>>

    @Query("""SELECT dose_logs.*, medicines.name AS medicineName, schedules.dosage AS dosage FROM dose_logs
        JOIN schedules ON schedules.id = dose_logs.scheduleId JOIN medicines ON medicines.id = schedules.medicineId
        WHERE scheduledAt >= :from AND scheduledAt < :until AND (:status IS NULL OR status = :status)
        ORDER BY scheduledAt DESC""")
    fun history(from: Long, until: Long, status: String? = null): Flow<List<HistoryRow>>

    @Query("SELECT status, COUNT(*) AS count FROM dose_logs WHERE scheduledAt >= :from AND scheduledAt < :until GROUP BY status")
    fun countByStatus(from: Long, until: Long): Flow<List<StatusCount>>

    @Query("DELETE FROM dose_logs WHERE id = :id")
    suspend fun remove(id: String)

    @Query("UPDATE dose_logs SET serverVersion = :version WHERE id = :id")
    suspend fun setServerVersion(id: String, version: Long)

    @Query("SELECT * FROM dose_logs WHERE serverVersion = 0")
    suspend fun unsynced(): List<DoseLog>
}

data class StatusCount(val status: String, val count: Int)

@Dao
interface SyncDao {
    @Insert
    suspend fun insert(operation: OutboxOperation): Long

    @Update
    suspend fun update(operation: OutboxOperation)

    @Query("DELETE FROM sync_outbox WHERE seq = :seq")
    suspend fun remove(seq: Long)

    @Query("DELETE FROM sync_outbox WHERE entityId = :entityId")
    suspend fun removeFor(entityId: String)

    @Query("SELECT * FROM sync_outbox ORDER BY seq")
    suspend fun operations(): List<OutboxOperation>

    @Query("SELECT * FROM sync_outbox WHERE entityId = :entityId ORDER BY seq")
    suspend fun operationsFor(entityId: String): List<OutboxOperation>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE state = 'pending'")
    fun pendingCount(): Flow<Int>

    @Query("SELECT entityId FROM sync_outbox")
    fun pendingEntities(): Flow<List<String>>

    @Query("SELECT * FROM sync_outbox WHERE state = 'rejected' ORDER BY seq")
    fun rejected(): Flow<List<OutboxOperation>>

    @Upsert
    suspend fun saveConflict(conflict: SyncConflict)

    @Query("SELECT * FROM sync_conflicts ORDER BY detectedAt")
    fun conflicts(): Flow<List<SyncConflict>>

    @Query("SELECT * FROM sync_conflicts WHERE entityId = :entityId")
    suspend fun conflict(entityId: String): SyncConflict?

    @Query("DELETE FROM sync_conflicts WHERE entityId = :entityId")
    suspend fun removeConflict(entityId: String)

    @Query("DELETE FROM sync_outbox") suspend fun clearOutbox()
    @Query("DELETE FROM sync_conflicts") suspend fun clearConflicts()
    @Query("UPDATE medicines SET serverVersion = 0") suspend fun resetMedicines()
    @Query("DELETE FROM favorites WHERE deleted = 1") suspend fun dropFavoriteTombstones()
    @Query("UPDATE favorites SET serverVersion = 0") suspend fun resetFavorites()
    @Query("UPDATE schedules SET serverVersion = 0") suspend fun resetSchedules()
    @Query("UPDATE dose_logs SET serverVersion = 0") suspend fun resetDoseLogs()

    /** After the cloud copy was erased: every local record becomes "never sent" again. */
    @Transaction
    suspend fun forgetServerState() {
        clearOutbox(); clearConflicts(); resetMedicines(); dropFavoriteTombstones()
        resetFavorites(); resetSchedules(); resetDoseLogs()
    }

    @Upsert
    suspend fun putMeta(meta: SyncMeta)

    @Query("SELECT value FROM sync_meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    @Query("SELECT value FROM sync_meta WHERE `key` = :key")
    fun observeMeta(key: String): Flow<String?>
}
