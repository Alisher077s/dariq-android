package kz.aiu.dariq.sync

import androidx.room.withTransaction
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.DoseLog
import kz.aiu.dariq.data.Favorite
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.OutboxOperation
import kz.aiu.dariq.data.OutboxState
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.SyncConflict
import kz.aiu.dariq.data.SyncEntity
import kz.aiu.dariq.data.SyncMeta
import kz.aiu.dariq.data.newId
import java.time.Clock

object SyncKeys {
    const val CURSOR = "cursor"
    const val CONSENT = "consent"
    const val STATUS = "status"
    const val LAST_SYNC = "lastSyncAt"
}

/** Last outcome, stored per account so the UI can show it offline. */
object SyncStatus {
    const val OK = "ok"
    const val OFFLINE = "offline"
    const val SESSION_EXPIRED = "session"
    const val CONSENT_REQUIRED = "consent"
    const val ERROR = "error"
}

data class SyncReport(val pushed: Int, val conflicts: Int, val rejected: Int, val pulled: Int, val touchedSchedules: Set<String>)

enum class Resolution { KEEP_LOCAL, KEEP_SERVER }

/**
 * Client half of the sync protocol for one account database. Pulls first, so records another device
 * already created (same OpenFDA label, same favourite, same dose) are adopted instead of duplicated,
 * then pushes the outbox in batches.
 */
class SyncEngine(private val db: DariqDatabase, private val api: SyncApi, private val clock: Clock = Clock.systemUTC()) {
    private val sync get() = db.sync()

    suspend fun run(): SyncReport {
        val touched = HashSet<String>()
        val pulled = pull(touched)
        val (pushed, conflicts, rejected) = push()
        val pulledAfter = if (pushed > 0) pull(touched) else 0
        sync.putMeta(SyncMeta(SyncKeys.LAST_SYNC, clock.millis().toString()))
        sync.putMeta(SyncMeta(SyncKeys.STATUS, SyncStatus.OK))
        return SyncReport(pushed, conflicts, rejected, pulled + pulledAfter, touched)
    }

    // ---- push ---------------------------------------------------------------------------------

    private suspend fun push(): Triple<Int, Int, Int> {
        var applied = 0; var conflicts = 0; var rejected = 0
        repeat(MAX_ROUNDS) {
            val batch = freeze(OutboxPlanner.nextBatch(sync.operations()))
            if (batch.isEmpty()) return Triple(applied, conflicts, rejected)
            val response = api.push(batch.map { it.toDto() })
            val results = response.results.orEmpty().associateBy { it.operationId }
            db.withTransaction {
                for (op in batch) {
                    // A missing result means the server did not process it; the same operation is resent later.
                    val result = results[op.operationId] ?: continue
                    when (result.status) {
                        OperationStatus.APPLIED -> { onApplied(op, result); applied++ }
                        OperationStatus.CONFLICT -> { onConflict(op, result); conflicts++ }
                        else -> { onRejected(op, result); rejected++ }
                    }
                }
            }
            if (results.isEmpty()) return Triple(applied, conflicts, rejected)
        }
        return Triple(applied, conflicts, rejected)
    }

    /**
     * Fixes payload and baseVersion of each operation before it leaves the phone. A resend after a lost
     * response therefore carries identical content and the server replays its stored result.
     */
    private suspend fun freeze(batch: List<OutboxOperation>): List<OutboxOperation> = db.withTransaction {
        batch.mapNotNull { op ->
            if (op.frozen) return@mapNotNull op.copy(attempts = op.attempts + 1).also { sync.update(it) }
            val snapshot = snapshot(op)
            if (snapshot == null || (op.deleted && snapshot.first == 0L)) {
                // Deleted before the server ever saw it, or the row is gone: nothing to send.
                sync.remove(op.seq)
                return@mapNotNull null
            }
            val (version, payload) = snapshot
            op.copy(baseVersion = version, payload = if (op.deleted) null else payload?.toString(), attempts = op.attempts + 1)
                .also { sync.update(it) }
        }
    }

    /** Current server version and payload of the entity an operation refers to. */
    private suspend fun snapshot(op: OutboxOperation): Pair<Long, JsonElement?>? = when (op.entityType) {
        SyncEntity.MEDICINE -> db.medicines().bySyncId(op.entityId)?.let { it.serverVersion to SyncPayloads.medicine(it) }
        SyncEntity.FAVORITE -> db.favorites().bySyncId(op.entityId)?.let { f ->
            val medicine = db.medicines().medicine(f.medicineId) ?: return null
            f.serverVersion to SyncPayloads.favorite(medicine.syncId)
        }
        SyncEntity.SCHEDULE -> db.schedules().schedule(op.entityId)?.let { s ->
            val medicine = db.medicines().medicine(s.medicineId) ?: return null
            s.serverVersion to SyncPayloads.schedule(s, medicine.syncId)
        }
        SyncEntity.DOSE_LOG -> db.doseLogs().log(op.entityId)?.let { it.serverVersion to SyncPayloads.doseLog(it) }
        else -> null
    }

    private suspend fun onApplied(op: OutboxOperation, result: OperationResultDto) {
        val version = result.version ?: 0
        // The server may answer a duplicate create with the record it already has (same dose or favourite).
        if (result.entityId != op.entityId) rekey(op.entityType, op.entityId, result.entityId, version)
        else setVersion(op.entityType, op.entityId, version)
        sync.remove(op.seq)
        sync.removeConflict(op.entityId)
    }

    private suspend fun onConflict(op: OutboxOperation, result: OperationResultDto) {
        sync.update(op.copy(state = OutboxState.CONFLICT, lastError = result.code))
        sync.saveConflict(SyncConflict(entityId = op.entityId, entityType = op.entityType, operationSeq = op.seq,
            localPayload = op.payload, localDeleted = op.deleted, serverVersion = result.serverVersion ?: 0,
            serverDeleted = result.serverDeleted ?: false, serverPayload = result.serverPayload?.toString(),
            detectedAt = clock.millis()))
    }

    private suspend fun onRejected(op: OutboxOperation, result: OperationResultDto) {
        val retryable = (result.code == "PARENT_NOT_FOUND" && op.attempts < MAX_PARENT_RETRIES) ||
            // The server lost the stored conflict snapshot of an old replay and asks for a new operationId.
            result.code == "REPLAY_PAYLOAD_UNAVAILABLE"
        if (retryable) {
            // The parent may arrive in a later batch; resend as a fresh operation with current data.
            sync.update(op.copy(operationId = newId(), baseVersion = null, payload = null, lastError = result.code))
            return
        }
        sync.update(op.copy(state = OutboxState.REJECTED, lastError = result.code ?: "REJECTED"))
    }

    private suspend fun setVersion(type: String, id: String, version: Long) {
        when (type) {
            SyncEntity.MEDICINE -> db.medicines().bySyncId(id)?.let { db.medicines().setServerVersion(it.id, version) }
            SyncEntity.FAVORITE -> db.favorites().setServerVersion(id, version)
            SyncEntity.SCHEDULE -> db.schedules().setServerVersion(id, version)
            SyncEntity.DOSE_LOG -> db.doseLogs().setServerVersion(id, version)
        }
    }

    private suspend fun rekey(type: String, oldId: String, newId: String, version: Long) {
        when (type) {
            SyncEntity.FAVORITE -> db.favorites().bySyncId(oldId)?.let {
                db.favorites().remove(oldId)
                db.favorites().upsert(it.copy(syncId = newId, serverVersion = version))
            }
            SyncEntity.DOSE_LOG -> db.doseLogs().log(oldId)?.let {
                db.doseLogs().remove(oldId)
                db.doseLogs().upsert(it.copy(id = newId, serverVersion = version))
            }
            else -> setVersion(type, oldId, version)
        }
        sync.removeFor(oldId)
    }

    // ---- pull ---------------------------------------------------------------------------------

    private suspend fun pull(touched: MutableSet<String>): Int {
        var cursor = sync.meta(SyncKeys.CURSOR)
        var applied = 0
        repeat(MAX_PAGES) {
            val page = try { api.changes(cursor, PAGE_SIZE) }
            catch (_: SyncFailure.CursorExpired) {
                // The server compacted old changes: start over. Applying is idempotent by version.
                sync.putMeta(SyncMeta(SyncKeys.CURSOR, null))
                cursor = null
                return@repeat
            }
            db.withTransaction {
                page.changes.orEmpty().sortedBy { it.seq }.forEach { if (apply(it, touched)) applied++ }
                // The cursor moves only together with the changes it covers.
                if (!page.nextCursor.isNullOrEmpty()) sync.putMeta(SyncMeta(SyncKeys.CURSOR, page.nextCursor))
            }
            cursor = page.nextCursor?.takeIf { it.isNotEmpty() } ?: cursor
            if (!page.hasMore) return applied
        }
        return applied
    }

    /** Applies one remote change unless local edits of the same record are waiting. Returns true if stored. */
    internal suspend fun apply(change: ChangeDto, touched: MutableSet<String>): Boolean {
        if (sync.operationsFor(change.entityId).isNotEmpty() || sync.conflict(change.entityId) != null) {
            // Our pending edit goes out with an old baseVersion; the server will report a conflict and the
            // user decides. Never overwrite unsent local data here.
            return false
        }
        return when (change.entityType) {
            SyncEntity.MEDICINE -> applyMedicine(change)
            SyncEntity.FAVORITE -> applyFavorite(change)
            SyncEntity.SCHEDULE -> applySchedule(change, touched)
            SyncEntity.DOSE_LOG -> applyDoseLog(change)
            else -> false
        }
    }

    private suspend fun applyMedicine(change: ChangeDto): Boolean {
        val dao = db.medicines()
        val bySync = dao.bySyncId(change.entityId)
        if (bySync != null && bySync.serverVersion >= change.version) return false
        if (change.deleted) {
            // Labels are also search cache; a cloud deletion only clears the link to the server copy.
            bySync?.let { dao.update(it.copy(serverVersion = change.version)) }
            return bySync != null
        }
        val remote = SyncPayloads.readMedicine(change.payload) ?: return false
        if (bySync != null) {
            dao.setServerVersion(bySync.id, change.version)
            return true
        }
        val localId = remote.sourceId.ifEmpty { change.entityId }
        val sameLabel = dao.medicine(localId)
        if (sameLabel != null) {
            // Both devices saved the same OpenFDA label: adopt the server's id, drop our unsent create.
            sync.removeFor(sameLabel.syncId)
            sync.removeConflict(sameLabel.syncId)
            dao.update(sameLabel.copy(syncId = change.entityId, serverVersion = change.version))
        } else {
            dao.insert(Medicine(localId, remote.name, remote.generic, remote.manufacturer, remote.ingredients,
                remote.indications, remote.warnings, remote.contraindications, clock.millis(), change.entityId, change.version,
                source = remote.source, form = remote.form, registrationNumber = remote.registrationNumber,
                country = remote.country, registrationExpiryDate = remote.registrationExpiryDate,
                registrationStatus = remote.registrationStatus))
        }
        return true
    }

    private suspend fun applyFavorite(change: ChangeDto): Boolean {
        val dao = db.favorites()
        val existing = dao.bySyncId(change.entityId)
        if (existing != null && existing.serverVersion >= change.version) return false
        if (change.deleted) {
            existing?.let { dao.upsert(it.copy(deleted = true, serverVersion = change.version, updatedAt = clock.millis())) }
            return existing != null
        }
        val medicine = SyncPayloads.readFavoriteMedicine(change.payload)?.let { db.medicines().bySyncId(it) } ?: return false
        val sameMedicine = dao.byMedicine(medicine.id)
        if (sameMedicine != null && sameMedicine.syncId != change.entityId) {
            sync.removeFor(sameMedicine.syncId)
            dao.remove(sameMedicine.syncId)
        }
        dao.upsert(Favorite(change.entityId, medicine.id, deleted = false, serverVersion = change.version, updatedAt = clock.millis()))
        return true
    }

    private suspend fun applySchedule(change: ChangeDto, touched: MutableSet<String>): Boolean {
        val dao = db.schedules()
        val existing = dao.schedule(change.entityId)
        if (existing != null && existing.serverVersion >= change.version) return false
        if (change.deleted) {
            // Archive, never delete: dose history keeps pointing at this schedule.
            existing?.let { dao.upsert(it.copy(archived = true, enabled = false, serverVersion = change.version, updatedAt = clock.millis())) }
            if (existing != null) touched += change.entityId
            return existing != null
        }
        val remote = SyncPayloads.readSchedule(change.payload) ?: return false
        val medicine = db.medicines().bySyncId(remote.medicineSyncId) ?: return false
        dao.upsert(Schedule(id = change.entityId, medicineId = medicine.id, dosage = remote.dosage, hour = remote.hour,
            minute = remote.minute, weekdays = remote.weekdayMask, startDate = remote.startDate, endDate = remote.endDate,
            zoneId = remote.zoneId, enabled = remote.enabled, archived = false, serverVersion = change.version,
            updatedAt = clock.millis()))
        touched += change.entityId
        return true
    }

    private suspend fun applyDoseLog(change: ChangeDto): Boolean {
        val dao = db.doseLogs()
        val existing = dao.log(change.entityId)
        if (existing != null && existing.serverVersion >= change.version) return false
        if (change.deleted) {
            existing?.let { dao.remove(it.id) }
            return existing != null
        }
        val remote = SyncPayloads.readDoseLog(change.payload) ?: return false
        if (db.schedules().schedule(remote.scheduleId) == null) return false
        dao.forIntake(remote.scheduleId, remote.scheduledAt)?.let { local ->
            if (local.id != change.entityId) {
                // The same intake was marked on two devices; the server kept the first mark.
                sync.removeFor(local.id)
                dao.remove(local.id)
            }
        }
        dao.upsert(DoseLog(id = change.entityId, scheduleId = remote.scheduleId, scheduledAt = remote.scheduledAt,
            status = remote.status, actualTakenAt = remote.actualTakenAt, recordedAt = existing?.recordedAt ?: clock.millis(),
            serverVersion = change.version, updatedAt = clock.millis()))
        return true
    }

    // ---- conflicts ----------------------------------------------------------------------------

    /**
     * Applies the user's choice. KEEP_LOCAL resends the local state on top of the server version (this also
     * restores a record deleted elsewhere). KEEP_SERVER stores the server state and drops the local edit.
     */
    suspend fun resolve(entityId: String, resolution: Resolution, touched: MutableSet<String> = HashSet()) = db.withTransaction {
        val conflict = sync.conflict(entityId) ?: return@withTransaction
        val operations = sync.operationsFor(entityId)
        when (resolution) {
            Resolution.KEEP_LOCAL -> {
                operations.forEach { sync.remove(it.seq) }
                setVersion(conflict.entityType, entityId, conflict.serverVersion)
                val stillDeleted = conflict.localDeleted && conflict.serverDeleted
                if (!stillDeleted) {
                    sync.insert(OutboxOperation(entityType = conflict.entityType, entityId = entityId,
                        deleted = conflict.localDeleted, createdAt = clock.millis()))
                }
            }
            Resolution.KEEP_SERVER -> {
                operations.forEach { sync.remove(it.seq) }
                sync.removeConflict(entityId)
                val change = ChangeDto(seq = 0, entityType = conflict.entityType, entityId = entityId,
                    version = conflict.serverVersion, deleted = conflict.serverDeleted,
                    payload = conflict.serverPayload?.let { JsonParser.parseString(it) })
                setVersion(conflict.entityType, entityId, 0)
                apply(change, touched)
                if (conflict.entityType == SyncEntity.SCHEDULE) touched += entityId
            }
        }
        sync.removeConflict(entityId)
    }

    private fun OutboxOperation.toDto() = OperationDto(operationId, entityType, entityId, baseVersion ?: 0, deleted,
        payload?.let { JsonParser.parseString(it) })

    companion object {
        const val PAGE_SIZE = 100
        private const val MAX_PAGES = 100
        private const val MAX_ROUNDS = 20
        private const val MAX_PARENT_RETRIES = 3
    }
}
