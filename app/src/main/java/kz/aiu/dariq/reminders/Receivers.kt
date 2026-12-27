package kz.aiu.dariq.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.LocalStore
import kz.aiu.dariq.data.MarkResult
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.domain.OccurrenceCalculator
import kz.aiu.dariq.sync.SyncScheduler
import java.time.Duration
import java.time.Instant

private val uuidPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Runs [block] off the main thread while keeping the broadcast alive until it finishes. */
private fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try { block() } finally { pending.finish() }
    }
}

/** Owner and schedule come from the data URI we created; anything else is ignored. */
internal fun parseTarget(uri: Uri?, authority: String, segments: Int): List<String>? {
    if (uri == null || uri.scheme != "dariq" || uri.authority != authority) return null
    val parts = uri.pathSegments
    if (parts.size != segments || !DariqDatabase.isValidOwner(parts[0]) || !uuidPattern.matches(parts[1])) return null
    return parts
}

/** Fires at an intake time: shows the reminder and registers the next intake. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val (owner, scheduleId) = parseTarget(intent.data, "reminder", 2) ?: return
        val at = Instant.ofEpochMilli(intent.getLongExtra(AlarmReminderScheduler.EXTRA_AT, 0))
        async {
            if (DariqDatabase.activeOwner(context) != owner) return@async
            val db = DariqDatabase.forOwner(context, owner)
            val schedule = db.schedules().schedule(scheduleId) ?: return@async
            val now = Instant.now()
            val rule = schedule.rule()
            val real = OccurrenceCalculator.on(rule, at.atZone(rule.zone).toLocalDate())?.toInstant() == at
            // An alarm that is hours late (device off, clock moved) is not shown as if it were due now.
            if (real && Duration.between(at, now) <= STALE_AFTER) {
                val name = db.medicines().medicine(schedule.medicineId)?.name
                if (name != null && db.doseLogs().forIntake(scheduleId, at.toEpochMilli()) == null) {
                    Reminders.notify(context, owner, schedule, name, at)
                }
            }
            Reminders.coordinator(context).refresh(owner, schedule, maxOf(now, at))
        }
    }

    companion object {
        const val ACTION_FIRE = "kz.aiu.dariq.action.REMINDER"
        val STALE_AFTER: Duration = Duration.ofHours(2)
    }
}

/** "Taken" and "Skip" buttons. Repeated or concurrent taps write exactly one mark. */
class DoseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = when (intent.action) {
            ACTION_TAKEN -> DoseStatus.TAKEN
            ACTION_SKIP -> DoseStatus.SKIPPED
            else -> return
        }
        val (owner, scheduleId, atText) = parseTarget(intent.data, "dose", 3) ?: return
        val at = atText.toLongOrNull()?.takeIf { it > 0 } ?: return
        async {
            if (DariqDatabase.activeOwner(context) != owner) {
                Reminders.cancelNotification(context, owner, scheduleId)
                return@async
            }
            val result = LocalStore(DariqDatabase.forOwner(context, owner)).markDose(scheduleId, at, status)
            Reminders.cancelNotification(context, owner, scheduleId)
            if (result is MarkResult.Recorded) SyncScheduler.requestSync(context, owner)
        }
    }

    companion object {
        const val ACTION_TAKEN = "kz.aiu.dariq.action.DOSE_TAKEN"
        const val ACTION_SKIP = "kz.aiu.dariq.action.DOSE_SKIPPED"
    }
}

/**
 * Restores alarms when Android drops or shifts them: reboot, app update, manual clock or zone change,
 * and when the user grants exact alarm access.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        async { Reminders.restoreAll(context) }
    }

    companion object {
        /** Same value as AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED (API 31). */
        const val EXACT_ALARM_ACCESS_CHANGED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        val HANDLED = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, EXACT_ALARM_ACCESS_CHANGED)
    }
}
