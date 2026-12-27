package kz.aiu.dariq.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.time.Instant

/**
 * AlarmManager implementation. Exact alarms are used when Android allows them
 * (`canScheduleExactAlarms()` on Android 12+); otherwise `setAndAllowWhileIdle` still fires in Doze,
 * only a few minutes late. Nothing here throws SecurityException.
 */
class AlarmReminderScheduler(context: Context) : ReminderScheduler {
    private val context = context.applicationContext
    private val alarms = this.context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    override fun schedule(owner: String, scheduleId: String, at: Instant): AlarmPrecision {
        val pending = PendingIntent.getBroadcast(context, 0, intent(owner, scheduleId).putExtra(EXTRA_AT, at.toEpochMilli()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return if (canScheduleExact()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
                AlarmPrecision.EXACT
            } catch (_: SecurityException) {
                // Access can be revoked between the check and the call.
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
                AlarmPrecision.INEXACT
            }
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
            AlarmPrecision.INEXACT
        }
    }

    override fun cancel(owner: String, scheduleId: String) {
        val pending = PendingIntent.getBroadcast(context, 0, intent(owner, scheduleId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE) ?: return
        alarms.cancel(pending)
        pending.cancel()
    }

    /** The data URI makes the PendingIntent unique per owner and schedule; extras do not. */
    private fun intent(owner: String, scheduleId: String) = Intent(context, ReminderReceiver::class.java)
        .setAction(ReminderReceiver.ACTION_FIRE)
        .setData(Uri.Builder().scheme("dariq").authority("reminder").appendPath(owner).appendPath(scheduleId).build())

    companion object {
        const val EXTRA_AT = "at"
    }
}
