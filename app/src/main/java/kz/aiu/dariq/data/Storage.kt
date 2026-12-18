package kz.aiu.dariq.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "medicines")
data class Medicine(
    @PrimaryKey val id: String,
    val name: String,
    val generic: String,
    val manufacturer: String,
    val ingredients: String,
    val indications: String,
    val warnings: String,
    val contraindications: String,
    val saved: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "schedules",
    foreignKeys = [ForeignKey(entity = Medicine::class, parentColumns = ["id"], childColumns = ["medicineId"])],
    indices = [Index("medicineId")])
data class Schedule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: String,
    val dosage: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true
)

@Entity(tableName = "dose_logs",
    foreignKeys = [ForeignKey(entity = Schedule::class, parentColumns = ["id"], childColumns = ["scheduleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["scheduleId", "scheduledAt"], unique = true)])
data class DoseLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: Long,
    val scheduledAt: Long,
    val status: String,
    val recordedAt: Long = System.currentTimeMillis()
)

data class ScheduleRow(
    @Embedded val schedule: Schedule,
    val medicineName: String
)

@Dao
interface DariqDao {
    @Query("SELECT * FROM medicines WHERE saved = 1 ORDER BY name")
    fun saved(): Flow<List<Medicine>>
    @Query("SELECT * FROM medicines")
    fun allMedicines(): Flow<List<Medicine>>
    @Query("SELECT * FROM medicines ORDER BY updatedAt DESC")
    suspend fun cached(): List<Medicine>
    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun medicine(id: String): Medicine?
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMedicine(medicine: Medicine): Long
    @Query("UPDATE medicines SET saved = :saved WHERE id = :id")
    suspend fun setSaved(id: String, saved: Boolean)
    @Query("SELECT schedules.*, medicines.name AS medicineName FROM schedules JOIN medicines ON medicines.id = schedules.medicineId ORDER BY hour, minute")
    fun schedules(): Flow<List<ScheduleRow>>
    @Query("SELECT * FROM schedules WHERE id = :id")
    suspend fun schedule(id: Long): Schedule?
    @Query("SELECT * FROM schedules WHERE enabled = 1")
    suspend fun enabledSchedules(): List<Schedule>
    @Insert suspend fun insertSchedule(schedule: Schedule): Long
    @Update suspend fun updateSchedule(schedule: Schedule)
    @Query("DELETE FROM schedules WHERE id = :id")
    suspend fun deleteSchedule(id: Long)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun log(log: DoseLog)
    @Query("SELECT * FROM dose_logs ORDER BY scheduledAt DESC")
    fun logs(): Flow<List<DoseLog>>
}

@Database(entities = [Medicine::class, Schedule::class, DoseLog::class], version = 1, exportSchema = false)
abstract class DariqDatabase : RoomDatabase() {
    abstract fun dao(): DariqDao
    companion object {
        private val instances = mutableMapOf<String, DariqDatabase>()
        private val ownerPattern = Regex("[0-9a-f]{32}")
        private fun preferences(context: Context) =
            context.getSharedPreferences("local_account", Context.MODE_PRIVATE)

        fun activeOwner(context: Context): String? =
            preferences(context).getString("owner", null)?.takeIf(ownerPattern::matches)

        /** Only call with an authenticated server user ID. */
        fun activate(context: Context, owner: String?) {
            require(owner == null || ownerPattern.matches(owner))
            preferences(context).edit().putString("owner", owner).commit()
        }

        fun get(context: Context): DariqDatabase = forOwner(context, activeOwner(context))

        @Synchronized
        fun forOwner(context: Context, owner: String?): DariqDatabase {
            require(owner == null || ownerPattern.matches(owner))
            val name = if (owner == null) "dariq_guest.db" else "dariq_${owner}.db"
            return instances.getOrPut(name) {
                Room.databaseBuilder(context.applicationContext, DariqDatabase::class.java, name).build()
            }
        }
    }
}
