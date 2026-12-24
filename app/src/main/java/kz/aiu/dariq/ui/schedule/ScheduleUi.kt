package kz.aiu.dariq.ui.schedule

import kz.aiu.dariq.data.ScheduleRow
import kz.aiu.dariq.domain.OccurrenceCalculator
import kz.aiu.dariq.reminders.ReminderStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One intake on the day view: the schedule row and the instant computed by the domain calculator. */
data class PlannedDose(val row: ScheduleRow, val at: Instant)

/** What the reminder banner should say; ordered by what the user has to fix first. */
enum class ReminderProblem { PERMISSION_NEEDED, PERMISSION_DENIED, NOTIFICATIONS_OFF, CHANNEL_OFF, INEXACT }

/** Lifecycle label of a schedule shown on its card, always as text and not only colour. */
enum class ScheduleLifecycle { ACTIVE, DISABLED, NOT_STARTED, FINISHED }

object ScheduleUi {
    /**
     * Intakes of [date] in [zone], sorted by time. Uses [OccurrenceCalculator], so disabled,
     * not yet started and finished schedules and unselected weekdays are handled by the domain rules.
     */
    fun dayPlan(rows: List<ScheduleRow>, date: LocalDate, zone: ZoneId): List<PlannedDose> {
        val byId = rows.associateBy { it.schedule.id }
        return OccurrenceCalculator.day(rows.associate { it.schedule.id to it.schedule.rule() }, date, zone)
            .mapNotNull { occurrence -> byId[occurrence.scheduleId]?.let { PlannedDose(it, occurrence.at) } }
    }

    fun lifecycle(row: ScheduleRow, today: LocalDate): ScheduleLifecycle {
        val s = row.schedule
        val start = LocalDate.parse(s.startDate)
        val end = s.endDate?.let(LocalDate::parse)
        return when {
            !s.enabled -> ScheduleLifecycle.DISABLED
            end != null && end.isBefore(today) -> ScheduleLifecycle.FINISHED
            start.isAfter(today) -> ScheduleLifecycle.NOT_STARTED
            else -> ScheduleLifecycle.ACTIVE
        }
    }

    /** Enabled schedules first by time, then disabled ones; finished ones count as active but go last. */
    fun split(rows: List<ScheduleRow>, today: LocalDate): Pair<List<ScheduleRow>, List<ScheduleRow>> {
        val (enabled, disabled) = rows.partition { it.schedule.enabled }
        val byTime = compareBy<ScheduleRow>({ lifecycle(it, today) == ScheduleLifecycle.FINISHED },
            { it.schedule.hour }, { it.schedule.minute }, { it.medicineName.lowercase() })
        return enabled.sortedWith(byTime) to disabled.sortedWith(byTime)
    }

    /**
     * The most important reminder problem, or null when reminders can arrive on time.
     * [permissionDenied] is true once the user refused the runtime permission.
     */
    fun reminderProblem(status: ReminderStatus, permissionDenied: Boolean): ReminderProblem? = when {
        !status.notificationsPermitted && permissionDenied -> ReminderProblem.PERMISSION_DENIED
        !status.notificationsPermitted -> ReminderProblem.PERMISSION_NEEDED
        !status.notificationsEnabled -> ReminderProblem.NOTIFICATIONS_OFF
        !status.channelEnabled -> ReminderProblem.CHANNEL_OFF
        !status.exactAlarms -> ReminderProblem.INEXACT
        else -> null
    }
}
