package kz.aiu.dariq.data

import kotlinx.coroutines.flow.first
import androidx.room.withTransaction
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.domain.OccurrenceCalculator
import kz.aiu.dariq.domain.ScheduleError
import kz.aiu.dariq.domain.ScheduleValidation
import kz.aiu.dariq.domain.Weekdays
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** What the user typed in the schedule form. */
data class ScheduleInput(
    val dosage: String,
    val hour: Int,
    val minute: Int,
    val weekdays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val zoneId: String,
    val enabled: Boolean = true,
)

class ScheduleValidationException(val errors: List<ScheduleError>) : IllegalArgumentException(errors.joinToString())

sealed interface MarkResult {
    data class Recorded(val log: DoseLog) : MarkResult
    data class AlreadyMarked(val log: DoseLog) : MarkResult
    /** The schedule is gone, archived, edited, or the time is not one of its intakes. */
    data object Stale : MarkResult
}

/**
 * All user mutations of one account database. Each change and its sync operation are written in
 * one Room transaction, so a crash can never leave a local edit that the server will not hear about.
 */
class LocalStore(val db: DariqDatabase, private val clock: Clock = Clock.systemUTC()) {
    private val medicines get() = db.medicines()
    private val favorites get() = db.favorites()
    private val schedules get() = db.schedules()
    private val logs get() = db.doseLogs()
    private val sync get() = db.sync()

    /**
     * Stores fresh catalog records. New records are inserted, changed records get new text while
     * keeping their key, sync id, version, favourite, schedules and history.
     */
    suspend fun cacheMedicines(fresh: List<Medicine>): List<Medicine> = db.withTransaction {
        fresh.distinctBy { it.id }.map { incoming ->
            val existing = medicines.medicine(incoming.id)
            when {
                existing == null -> fresh(incoming).copy(fetchedAt = now()).also { medicines.insert(it) }
                // Source dates are local only, so refreshing them sends nothing to the server.
                existing.sameContent(incoming) -> existing.copy(labelDate = incoming.labelDate, route = incoming.route,
                    form = incoming.form, registrationNumber = incoming.registrationNumber, country = incoming.country,
                    registrationExpiryDate = incoming.registrationExpiryDate, registrationStatus = incoming.registrationStatus,
                    fetchedAt = now()).also { medicines.update(it) }
                else -> {
                    val updated = existing.copy(name = incoming.name, generic = incoming.generic,
                        manufacturer = incoming.manufacturer, ingredients = incoming.ingredients,
                        indications = incoming.indications, warnings = incoming.warnings,
                        contraindications = incoming.contraindications, updatedAt = now(),
                        labelDate = incoming.labelDate, route = incoming.route, source = incoming.source,
                        form = incoming.form, registrationNumber = incoming.registrationNumber, country = incoming.country,
                        registrationExpiryDate = incoming.registrationExpiryDate, registrationStatus = incoming.registrationStatus,
                        fetchedAt = now())
                    medicines.update(updated)
                    if (updated.serverVersion > 0 && medicines.isPersonal(updated.id)) enqueue(SyncEntity.MEDICINE, updated.syncId)
                    updated
                }
            }
        }
    }

    /** Searches cached labels by brand, generic name or active ingredient without the network. */
    suspend fun searchLocal(query: String): List<Medicine> {
        val text = query.trim()
        return if (text.isEmpty()) emptyList() else medicines.searchLocal(text)
    }

    suspend fun setSaved(medicine: Medicine, saved: Boolean) = db.withTransaction {
        val stored = ensureMedicine(medicine)
        val favorite = favorites.byMedicine(stored.id)
        if (saved) {
            ensureMedicineQueued(stored)
            if (favorite == null) {
                val created = Favorite(medicineId = stored.id, updatedAt = now())
                favorites.upsert(created)
                enqueue(SyncEntity.FAVORITE, created.syncId)
            } else if (favorite.deleted) {
                favorites.upsert(favorite.copy(deleted = false, updatedAt = now()))
                enqueue(SyncEntity.FAVORITE, favorite.syncId)
            }
        } else if (favorite != null && !favorite.deleted) {
            if (favorite.serverVersion == 0L && sync.operationsFor(favorite.syncId).none { it.frozen }) {
                sync.removeFor(favorite.syncId)
                favorites.remove(favorite.syncId)
            } else {
                favorites.upsert(favorite.copy(deleted = true, updatedAt = now()))
                enqueue(SyncEntity.FAVORITE, favorite.syncId, deleted = true)
            }
        }
    }

    /**
     * Moves favourites saved as a guest into this account, so signing in does not lose them. They
     * leave the guest database, so a second account on the same phone does not receive them.
     * Safe to repeat: each favourite is written here before it is removed there.
     */
    suspend fun adoptFavorites(guest: DariqDatabase): Int {
        if (guest === db) return 0
        val saved = guest.medicines().saved().first()
        saved.forEach { medicine ->
            setSaved(medicine, true)
            guest.withTransaction {
                guest.favorites().byMedicine(medicine.id)?.let {
                    guest.sync().removeFor(it.syncId)
                    guest.favorites().remove(it.syncId)
                }
                guest.sync().removeFor(medicine.syncId)
            }
        }
        return saved.size
    }

    /** Creates or edits a schedule. Returns the stored row; throws [ScheduleValidationException]. */
    suspend fun saveSchedule(medicine: Medicine, input: ScheduleInput, existingId: String? = null): Schedule {
        val errors = ScheduleValidation.validate(input.dosage, input.hour, input.minute, input.weekdays,
            input.startDate, input.endDate, input.zoneId)
        if (errors.isNotEmpty()) throw ScheduleValidationException(errors)
        return db.withTransaction {
            val stored = ensureMedicine(medicine)
            ensureMedicineQueued(stored)
            val previous = existingId?.let { schedules.schedule(it) }
            require(existingId == null || (previous != null && !previous.archived)) { "Schedule no longer exists" }
            val schedule = (previous ?: Schedule(medicineId = stored.id, dosage = "", hour = 0, minute = 0,
                startDate = input.startDate.toString(), zoneId = input.zoneId)).copy(
                medicineId = stored.id, dosage = input.dosage.trim(), hour = input.hour, minute = input.minute,
                weekdays = Weekdays.toMask(input.weekdays), startDate = input.startDate.toString(),
                endDate = input.endDate?.toString(), zoneId = input.zoneId, enabled = input.enabled, updatedAt = now())
            schedules.upsert(schedule)
            enqueue(SyncEntity.SCHEDULE, schedule.id)
            schedule
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean): Schedule? = db.withTransaction {
        val schedule = schedules.schedule(id)?.takeIf { !it.archived } ?: return@withTransaction null
        if (schedule.enabled == enabled) return@withTransaction schedule
        schedule.copy(enabled = enabled, updatedAt = now()).also {
            schedules.upsert(it)
            enqueue(SyncEntity.SCHEDULE, it.id)
        }
    }

    /** Hides the schedule and stops its reminders. Its history stays and still names the medicine. */
    suspend fun archive(id: String): Schedule? = db.withTransaction {
        val schedule = schedules.schedule(id)?.takeIf { !it.archived } ?: return@withTransaction null
        schedule.copy(archived = true, enabled = false, updatedAt = now()).also {
            schedules.upsert(it)
            enqueue(SyncEntity.SCHEDULE, it.id, deleted = true)
        }
    }

    /**
     * Records "taken" or "skipped" for one intake. Safe to call twice for the same intake (two taps,
     * a redelivered intent): the unique index keeps the first mark and the second call reports it.
     */
    suspend fun markDose(scheduleId: String, scheduledAt: Long, status: DoseStatus): MarkResult = db.withTransaction {
        logs.forIntake(scheduleId, scheduledAt)?.let { return@withTransaction MarkResult.AlreadyMarked(it) }
        val schedule = schedules.schedule(scheduleId) ?: return@withTransaction MarkResult.Stale
        val at = Instant.ofEpochMilli(scheduledAt)
        val now = clock.instant()
        val expected = OccurrenceCalculator.on(schedule.rule(), at.atZone(schedule.rule().zone).toLocalDate())?.toInstant()
        if (expected != at || Duration.between(now, at) > EARLY_WINDOW) return@withTransaction MarkResult.Stale
        val log = DoseLog(scheduleId = scheduleId, scheduledAt = scheduledAt, status = status.wire,
            actualTakenAt = if (status == DoseStatus.TAKEN) now.toEpochMilli() else null,
            recordedAt = now.toEpochMilli())
        if (logs.insert(log) == -1L) return@withTransaction MarkResult.AlreadyMarked(logs.forIntake(scheduleId, scheduledAt)!!)
        enqueue(SyncEntity.DOSE_LOG, log.id)
        MarkResult.Recorded(log)
    }

    /** Queues everything the server has never seen; used when the user turns cloud sync on. */
    suspend fun enqueueUnsynced() = db.withTransaction {
        medicines.unsyncedPersonal().forEach { enqueue(SyncEntity.MEDICINE, it.syncId) }
        favorites.unsynced().forEach { enqueue(SyncEntity.FAVORITE, it.syncId) }
        schedules.unsynced().forEach { enqueue(SyncEntity.SCHEDULE, it.id) }
        logs.unsynced().forEach { enqueue(SyncEntity.DOSE_LOG, it.id) }
    }

    private suspend fun ensureMedicine(medicine: Medicine): Medicine =
        medicines.medicine(medicine.id) ?: fresh(medicine).also { medicines.insert(it) }

    /** A label new to this database gets its own sync identity; ids from elsewhere are never reused. */
    private fun fresh(medicine: Medicine) = medicine.copy(syncId = newId(), serverVersion = 0, updatedAt = now())

    private suspend fun ensureMedicineQueued(medicine: Medicine) {
        if (medicine.serverVersion == 0L && sync.operationsFor(medicine.syncId).isEmpty()) enqueue(SyncEntity.MEDICINE, medicine.syncId)
    }

    /**
     * Adds a sync operation, merging with an unsent one for the same entity. The payload is built when
     * the operation is first sent, so one unsent operation always carries the latest local state.
     */
    internal suspend fun enqueue(entityType: String, entityId: String, deleted: Boolean = false) {
        val operations = sync.operationsFor(entityId)
        val unsent = operations.lastOrNull { !it.frozen && it.state == OutboxState.PENDING }
        if (unsent != null) {
            if (unsent.deleted != deleted) sync.update(unsent.copy(deleted = deleted))
            return
        }
        sync.insert(OutboxOperation(entityType = entityType, entityId = entityId, deleted = deleted, createdAt = now()))
    }

    private fun now() = clock.millis()

    companion object {
        /** A dose can be marked this long before its time, e.g. when taken early with a meal. */
        val EARLY_WINDOW: Duration = Duration.ofHours(2)
    }
}
