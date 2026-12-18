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
        @Volatile private var instance: DariqDatabase? = null
        fun get(context: Context): DariqDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, DariqDatabase::class.java, "dariq.db")
                .build().also { instance = it }
        }
    }
}
