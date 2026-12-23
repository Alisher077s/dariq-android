package kz.aiu.dariq.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import kz.aiu.dariq.AppPreferences
import kz.aiu.dariq.MainActivity
import kz.aiu.dariq.R
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.Schedule
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What the schedule screen should warn about. Computed on demand, never cached. */
data class ReminderStatus(
    val notificationsPermitted: Boolean,
    val notificationsEnabled: Boolean,
    val channelEnabled: Boolean,
    val exactAlarms: Boolean,
) {
    val canNotify get() = notificationsPermitted && notificationsEnabled && channelEnabled
}

object Reminders {
    const val CHANNEL = "medicine_reminders"
    private const val NOTIFICATION_ID = 1
    private const val LEGACY_WORK_TAG = "dariq-reminder"

    fun scheduler(context: Context) = AlarmReminderScheduler(context)
    fun coordinator(context: Context) = ReminderCoordinator(scheduler(context))

    /** Creates or renames the channel in the app language. The id never changes. */
    fun channel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val localized = AppPreferences.localized(context)
        val channel = NotificationChannel(CHANNEL, localized.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_HIGH)
        channel.description = localized.getString(R.string.reminder_channel_description)
        channel.lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun status(context: Context): ReminderStatus {
        val manager = context.getSystemService(NotificationManager::class.java)
        val permitted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val channelOn = Build.VERSION.SDK_INT < 26 ||
            (manager.getNotificationChannel(CHANNEL)?.importance ?: NotificationManager.IMPORTANCE_DEFAULT) != NotificationManager.IMPORTANCE_NONE
        return ReminderStatus(permitted, NotificationManagerCompat.from(context).areNotificationsEnabled(), channelOn,
            scheduler(context).canScheduleExact())
    }

    /** Re-registers every active schedule of the signed-in account. Call off the main thread. */
    suspend fun restoreAll(context: Context, owner: String? = DariqDatabase.activeOwner(context)) {
        // Version 1 kept reminders in WorkManager; they would duplicate the alarms.
        WorkManager.getInstance(context).cancelAllWorkByTag(LEGACY_WORK_TAG)
        if (owner == null || DariqDatabase.activeOwner(context) != owner) return
        val schedules = DariqDatabase.forOwner(context, owner).schedules().active()
        if (DariqDatabase.activeOwner(context) == owner) coordinator(context).restore(owner, schedules)
    }

    /** Call after a schedule was created, edited, enabled, disabled or archived. */
    fun refresh(context: Context, owner: String?, schedule: Schedule) {
        if (owner == null || DariqDatabase.activeOwner(context) != owner) return
        coordinator(context).refresh(owner, schedule)
        if (schedule.archived || !schedule.enabled) cancelNotification(context, owner, schedule.id)
    }

    /** Stops every alarm of an account that signed out, so its reminders never reach the next user. */
    suspend fun cancelOwner(context: Context, owner: String) {
        val ids = DariqDatabase.forOwner(context, owner).schedules().active().map { it.id }
        coordinator(context).remove(owner, ids)
    }

    fun clearVisible(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }

    fun cancelNotification(context: Context, owner: String, scheduleId: String) {
        context.getSystemService(NotificationManager::class.java).cancel(tag(owner, scheduleId), NOTIFICATION_ID)
    }

    private fun tag(owner: String, scheduleId: String) = "$owner:$scheduleId"

    /**
     * Shows the reminder. The lock screen sees only a generic public version: the medicine name and
     * dosage stay hidden until the device is unlocked.
     */
    fun notify(context: Context, owner: String, schedule: Schedule, medicineName: String, at: Instant): Boolean {
        if (!status(context).canNotify) return false
        channel(context)
        val text = AppPreferences.localized(context)
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(text.resources.configuration.locales[0])
            .format(at.atZone(ZoneId.systemDefault()))
        val open = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun action(action: String) = PendingIntent.getBroadcast(context, 0,
            Intent(context, DoseActionReceiver::class.java).setAction(action)
                .setData(doseUri(owner, schedule.id, at.toEpochMilli())),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val public = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(text.getString(R.string.app_name))
            .setContentText(text.getString(R.string.reminder_public)).build()
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(text.getString(R.string.reminder_title, medicineName))
            .setContentText(text.getString(R.string.reminder_text, time, schedule.dosage))
            .setSubText(text.getString(R.string.app_name))
            .setWhen(at.toEpochMilli()).setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setContentIntent(open).setAutoCancel(true)
            .addAction(0, text.getString(R.string.reminder_taken), action(DoseActionReceiver.ACTION_TAKEN))
            .addAction(0, text.getString(R.string.reminder_skip), action(DoseActionReceiver.ACTION_SKIP))
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(tag(owner, schedule.id), NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) { false }
    }

    /** One URI per intake keeps "Taken" and "Skip" PendingIntents of different intakes apart. */
    fun doseUri(owner: String, scheduleId: String, at: Long): Uri = Uri.Builder().scheme("dariq").authority("dose")
        .appendPath(owner).appendPath(scheduleId).appendPath(at.toString()).build()
}
