package kz.aiu.dariq.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import kz.aiu.dariq.MainActivity
import kz.aiu.dariq.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

fun nextOccurrence(hour: Int, minute: Int, now: ZonedDateTime): Long {
    val today = now.toLocalDate().atTime(hour, minute).atZone(now.zone)
    return (if (today.isAfter(now)) today else now.toLocalDate().plusDays(1)
        .atTime(hour, minute).atZone(now.zone)).toInstant().toEpochMilli()
}

object Reminders {
    const val CHANNEL = "medicine_reminders"
    fun enqueue(context: Context, schedule: Schedule, expectedOwner: String? = null) {
        if (!schedule.enabled) return
        val owner = DariqDatabase.activeOwner(context) ?: return
        if (expectedOwner != null && owner != expectedOwner) return
        val at = nextOccurrence(schedule.hour, schedule.minute, ZonedDateTime.now())
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInputData(workDataOf("schedule" to schedule.id, "at" to at, "owner" to owner))
            .setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .addTag("dariq-reminder").addTag("owner-$owner").addTag("schedule-$owner-${schedule.id}").build()
        WorkManager.getInstance(context).enqueueUniqueWork("dose-$owner-${schedule.id}-$at", ExistingWorkPolicy.KEEP, request)
    }
    fun cancel(context: Context, id: Long, owner: String? = DariqDatabase.activeOwner(context)) {
        if (owner == null) return
        WorkManager.getInstance(context).cancelAllWorkByTag("schedule-$owner-$id").result.get()
    }
    fun cancelOwner(context: Context, owner: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag("owner-$owner")
    }
    fun clearVisible(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }
    fun channel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Напоминания о приёме", NotificationManager.IMPORTANCE_HIGH))
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("schedule", -1)
        val at = inputData.getLong("at", 0)
        val owner = inputData.getString("owner") ?: return Result.success()
        if (DariqDatabase.activeOwner(applicationContext) != owner) return Result.success()
        val dao = DariqDatabase.forOwner(applicationContext, owner).dao()
        val schedule = dao.schedule(id) ?: return Result.success()
        if (!schedule.enabled) return Result.success()
        val name = dao.medicine(schedule.medicineId)?.name ?: return Result.success()
        // Ignore work that became stale after an edit or a long device shutdown.
        val local = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
        val age = System.currentTimeMillis() - at
        val matches = local.hour == schedule.hour && local.minute == schedule.minute
        if (matches && age in 0..7200000) {
            Reminders.channel(applicationContext)
            val permitted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                applicationContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (permitted) {
                val open = PendingIntent.getActivity(applicationContext, 0,
                    Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                fun action(status: String, offset: Int): PendingIntent = PendingIntent.getBroadcast(
                    applicationContext, (id * 2 + offset).toInt(),
                    Intent(applicationContext, DoseActionReceiver::class.java)
                        .setAction("dose-$id-$at-$status")
                        .putExtra("schedule", id).putExtra("at", at).putExtra("status", status).putExtra("owner", owner),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val notification = NotificationCompat.Builder(applicationContext, Reminders.CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Пора принять препарат")
                    .setContentText("$name · ${schedule.dosage}")
                    .setContentIntent(open).setAutoCancel(true)
                    .addAction(0, "Принято", action("Принято", 0))
                    .addAction(0, "Пропущено", action("Пропущено", 1)).build()
                try {
                    applicationContext.getSystemService(NotificationManager::class.java)
                        .notify(id.toString(), 1, notification)
                } catch (_: SecurityException) { }
            }
        }
        dao.schedule(id)?.let { Reminders.enqueue(applicationContext, it, owner) }
        return Result.success()
    }
}

class DoseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("schedule", -1)
        val at = intent.getLongExtra("at", 0)
        val owner = intent.getStringExtra("owner") ?: return
        if (DariqDatabase.activeOwner(context) != owner) return
        val status = intent.getStringExtra("status") ?: return
        if (id < 0 || at <= 0 || status !in setOf("Принято", "Пропущено")) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = DariqDatabase.forOwner(context, owner).dao()
                if (dao.schedule(id) != null) dao.log(DoseLog(scheduleId = id, scheduledAt = at, status = status))
                context.getSystemService(NotificationManager::class.java).cancel(id.toString(), 1)
            } finally { pending.finish() }
        }
    }
}

class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                DariqDatabase.get(context).dao().enabledSchedules().forEach {
                    Reminders.cancel(context, it.id)
                    Reminders.enqueue(context, it)
                }
            } finally { pending.finish() }
        }
    }
}
