package kz.aiu.dariq.data

import android.content.Context
import androidx.room.*
import kz.aiu.dariq.domain.ScheduleRule
import kz.aiu.dariq.domain.ScheduleValidation
import kz.aiu.dariq.domain.Weekdays
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

/** Entity names exactly as the Go sync contract spells them. */
object SyncEntity {
    const val MEDICINE = "medicine"
    const val FAVORITE = "favorite"
    const val SCHEDULE = "schedule"
    const val DOSE_LOG = "doseLog"
}

/**
 * A medicine label cached from OpenFDA. [id] is the OpenFDA label id and stays the local key;
 * [syncId] is the random UUID the server knows the user's copy by. A deterministic UUID would
 * collide between accounts, because the server uses the id as a global primary key.
 */
@Entity(tableName = "medicines", indices = [Index(value = ["syncId"], unique = true)])
data class Medicine(
    @PrimaryKey val id: String,
    val name: String,
    val generic: String,
    val manufacturer: String,
    val ingredients: String,
    val indications: String,
    val warnings: String,
    val contraindications: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = newId(),
    /** 0 while the server has never confirmed this record. */
    val serverVersion: Long = 0,
    /** `effective_time` of the OpenFDA label as `yyyyMMdd`; empty when the source did not give it. */
    val labelDate: String = "",
    /** Route of administration from the label; empty when unknown. */
    val route: String = "",
    /** When this phone last received the label from OpenFDA; 0 for rows that came from elsewhere. */
    val fetchedAt: Long = 0,
    /** Original source for the medicine record; not inferred from its display name. */
    @ColumnInfo(defaultValue = "'OPEN_FDA'") val source: String = MedicineSource.OPEN_FDA,
    /** Dosage form from the source, kept separate from administration route. */
    @ColumnInfo(defaultValue = "''") val form: String = "",
    @ColumnInfo(defaultValue = "''") val registrationNumber: String = "",
    @ColumnInfo(defaultValue = "''") val country: String = "",
    @ColumnInfo(defaultValue = "''") val registrationExpiryDate: String = "",
    @ColumnInfo(defaultValue = "''") val registrationStatus: String = "",
) {
    fun sameContent(other: Medicine) = name == other.name && generic == other.generic &&
        manufacturer == other.manufacturer && ingredients == other.ingredients &&
        indications == other.indications && warnings == other.warnings && contraindications == other.contraindications &&
        source == other.source && form == other.form && registrationNumber == other.registrationNumber &&
        country == other.country && registrationExpiryDate == other.registrationExpiryDate && registrationStatus == other.registrationStatus
}

object MedicineSource {
    const val OPEN_FDA = "OPEN_FDA"
    const val KAZAKHSTAN_REGISTER = "KAZAKHSTAN_REGISTER"
}

/** The user's library. A removed favourite stays as a tombstone until the server confirms it. */
@Entity(tableName = "favorites",
    foreignKeys = [ForeignKey(entity = Medicine::class, parentColumns = ["id"], childColumns = ["medicineId"])],
    indices = [Index(value = ["medicineId"], unique = true)])
data class Favorite(
    @PrimaryKey val syncId: String = newId(),
    val medicineId: String,
    val deleted: Boolean = false,
    val serverVersion: Long = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * One intake time of a medicine. Several intakes a day are several schedules.
 * Deleting archives the row instead, so dose history keeps its schedule and medicine.
 */
@Entity(tableName = "schedules",
    foreignKeys = [ForeignKey(entity = Medicine::class, parentColumns = ["id"], childColumns = ["medicineId"])],
    indices = [Index("medicineId"), Index("archived")])
data class Schedule(
    @PrimaryKey val id: String = newId(),
    val medicineId: String,
    /** Free text copied from the specialist's prescription; the app never computes doses. */
    val dosage: String,
    val hour: Int,
    val minute: Int,
    /** ISO weekdays as a bit mask: bit 0 = Monday .. bit 6 = Sunday. */
    val weekdays: Int = Weekdays.ALL_MASK,
    /** ISO date `YYYY-MM-DD`. */
    val startDate: String,
    val endDate: String? = null,
    val zoneId: String,
    val enabled: Boolean = true,
    val archived: Boolean = false,
    val serverVersion: Long = 0,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun rule(): ScheduleRule = ScheduleRule(hour, minute, Weekdays.fromMask(weekdays), LocalDate.parse(startDate),
        endDate?.let(LocalDate::parse), ScheduleValidation.parseZone(zoneId) ?: ZoneId.systemDefault(),
        enabled && !archived)
}

/**
 * A real user action on one intake. The unique (scheduleId, scheduledAt) index makes a repeated
 * notification action or a replayed sync change a no-op. No CASCADE: history outlives schedules.
 */
@Entity(tableName = "dose_logs",
    foreignKeys = [ForeignKey(entity = Schedule::class, parentColumns = ["id"], childColumns = ["scheduleId"])],
    indices = [Index(value = ["scheduleId", "scheduledAt"], unique = true), Index("scheduledAt")])
data class DoseLog(
    @PrimaryKey val id: String = newId(),
    val scheduleId: String,
    val scheduledAt: Long,
    /** `taken`, `skipped` or `missed`, see [kz.aiu.dariq.domain.DoseStatus]. */
    val status: String,
    val actualTakenAt: Long? = null,
    val recordedAt: Long = System.currentTimeMillis(),
    val serverVersion: Long = 0,
    val updatedAt: Long = recordedAt,
)

/**
 * A change waiting for the server. The payload and baseVersion are built from the current row when
 * the operation is first sent and then frozen, because the server rejects a replayed operationId
 * with different content.
 */
@Entity(tableName = "sync_outbox", indices = [Index(value = ["operationId"], unique = true), Index(value = ["entityType", "entityId"])])
data class OutboxOperation(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val operationId: String = newId(),
    val entityType: String,
    val entityId: String,
    val deleted: Boolean = false,
    val baseVersion: Long? = null,
    val payload: String? = null,
    /** `pending`, `conflict` or `rejected`. */
    val state: String = OutboxState.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val attempts: Int = 0,
    val lastError: String? = null,
) {
    val frozen: Boolean get() = baseVersion != null
}

object OutboxState {
    const val PENDING = "pending"
    const val CONFLICT = "conflict"
    const val REJECTED = "rejected"
}

/** Both sides of a version conflict, kept until the user chooses one. */
@Entity(tableName = "sync_conflicts")
data class SyncConflict(
    @PrimaryKey val entityId: String,
    val entityType: String,
    val operationSeq: Long,
    val localPayload: String?,
    val localDeleted: Boolean,
    val serverVersion: Long,
    val serverDeleted: Boolean,
    val serverPayload: String?,
    val detectedAt: Long = System.currentTimeMillis(),
)

/** Small key-value store for the change cursor, consent and last sync result. */
@Entity(tableName = "sync_meta")
data class SyncMeta(@PrimaryKey val key: String, val value: String?)

data class ScheduleRow(
    @Embedded val schedule: Schedule,
    val medicineName: String,
)

data class HistoryRow(
    @Embedded val log: DoseLog,
    val medicineName: String,
    val dosage: String,
)

@Database(
    entities = [Medicine::class, Favorite::class, Schedule::class, DoseLog::class,
        OutboxOperation::class, SyncConflict::class, SyncMeta::class],
    version = 4,
    exportSchema = true,
)
abstract class DariqDatabase : RoomDatabase() {
    abstract fun medicines(): MedicineDao
    abstract fun favorites(): FavoriteDao
    abstract fun schedules(): ScheduleDao
    abstract fun doseLogs(): DoseLogDao
    abstract fun sync(): SyncDao

    companion object {
        private val instances = mutableMapOf<String, DariqDatabase>()
        private val ownerPattern = Regex("[0-9a-f]{32}")
        private fun preferences(context: Context) =
            context.getSharedPreferences("local_account", Context.MODE_PRIVATE)

        fun activeOwner(context: Context): String? =
            preferences(context).getString("owner", null)?.takeIf(ownerPattern::matches)

        fun isValidOwner(owner: String?) = owner == null || ownerPattern.matches(owner)

        /** Only call with an authenticated server user ID. Call off the main thread. */
        fun activate(context: Context, owner: String?) {
            require(isValidOwner(owner))
            // commit(): receivers started right after a switch must see the new owner.
            @Suppress("ApplySharedPref")
            preferences(context).edit().putString("owner", owner).commit()
        }

        fun fileName(owner: String?) = if (owner == null) "dariq_guest.db" else "dariq_${owner}.db"

        fun get(context: Context): DariqDatabase = forOwner(context, activeOwner(context))

        @Synchronized
        fun forOwner(context: Context, owner: String?): DariqDatabase {
            require(isValidOwner(owner))
            val name = fileName(owner)
            return instances.getOrPut(name) { build(context.applicationContext, name) }
        }

        fun build(context: Context, name: String?): DariqDatabase {
            val builder = if (name == null) Room.inMemoryDatabaseBuilder(context, DariqDatabase::class.java)
                else Room.databaseBuilder(context, DariqDatabase::class.java, name)
            return builder.addMigrations(Migrations.v1to2(ZoneId.systemDefault().id), Migrations.v2to3, Migrations.v3to4).build()
        }
    }
}
