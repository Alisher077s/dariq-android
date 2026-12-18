package kz.aiu.dariq.journal

import android.content.Context
import androidx.room.*

@Database(entities = [Article::class], version = 1, exportSchema = false)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journal(): JournalDao
    companion object {
        @Volatile private var instance: JournalDatabase? = null
        fun get(context: Context): JournalDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, JournalDatabase::class.java, "journal.db")
                .build().also { instance = it }
        }
    }
}
