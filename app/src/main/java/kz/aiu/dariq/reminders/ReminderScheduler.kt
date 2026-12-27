package kz.aiu.dariq.reminders

import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.domain.OccurrenceCalculator
import java.time.Clock
import java.time.Instant

/** How precisely the platform lets us fire a reminder. */
enum class AlarmPrecision { EXACT, INEXACT }

/**
 * Registers one pending alarm per schedule. A new registration for the same owner and schedule
 * replaces the previous one, so edits never leave two alarms behind. Tests use a fake.
 */
interface ReminderScheduler {
    fun schedule(owner: String, scheduleId: String, at: Instant): AlarmPrecision
    fun cancel(owner: String, scheduleId: String)
}

/**
 * Decides which alarm each schedule needs. Pure apart from the [ReminderScheduler] it drives,
 * so creation, edits, disabling, archiving and restore after reboot are all unit-tested.
 */
class ReminderCoordinator(private val scheduler: ReminderScheduler, private val clock: Clock = Clock.systemUTC()) {
    /** Registers the next intake, or cancels when the schedule has none left. Returns the planned time. */
    fun refresh(owner: String, schedule: Schedule, after: Instant = clock.instant()): Instant? {
        val next = if (schedule.archived || !schedule.enabled) null else OccurrenceCalculator.next(schedule.rule(), after)
        if (next == null) scheduler.cancel(owner, schedule.id) else scheduler.schedule(owner, schedule.id, next)
        return next
    }

    /** Re-registers every schedule after boot, a clock or zone change, or an account switch. */
    fun restore(owner: String, schedules: List<Schedule>): Map<String, Instant?> =
        schedules.associate { it.id to refresh(owner, it) }

    fun remove(owner: String, scheduleIds: Collection<String>) = scheduleIds.forEach { scheduler.cancel(owner, it) }
}
