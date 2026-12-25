package kz.aiu.dariq.ui.schedule

import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.ScheduleRow
import kz.aiu.dariq.domain.Weekdays
import kz.aiu.dariq.reminders.ReminderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ScheduleUiTest {
    private val zone = ZoneId.of("Asia/Almaty")
    private val monday = LocalDate.of(2026, 12, 21)

    private fun row(id: String, hour: Int, name: String = "Test $id", days: Set<DayOfWeek> = Weekdays.ALL,
        start: LocalDate = monday.minusDays(7), end: LocalDate? = null, enabled: Boolean = true) =
        ScheduleRow(Schedule(id = id, medicineId = "m$id", dosage = "Тестовая запись", hour = hour, minute = 0,
            weekdays = Weekdays.toMask(days), startDate = start.toString(), endDate = end?.toString(),
            zoneId = zone.id, enabled = enabled), name)

    @Test fun dayPlanFollowsWeekdaysAndEnabledState() {
        val rows = listOf(row("a", 21), row("b", 8, days = setOf(DayOfWeek.TUESDAY)), row("c", 9, enabled = false))
        val monday = ScheduleUi.dayPlan(rows, monday, zone)
        assertEquals(listOf("a"), monday.map { it.row.schedule.id })
        val tuesday = ScheduleUi.dayPlan(rows, this.monday.plusDays(1), zone)
        assertEquals(listOf("b", "a"), tuesday.map { it.row.schedule.id })
        assertEquals(LocalTime.of(8, 0), tuesday.first().at.atZone(zone).toLocalTime())
    }

    @Test fun dayPlanRespectsPeriod() {
        val rows = listOf(row("a", 9, start = monday.plusDays(2)), row("b", 10, end = monday.minusDays(1)))
        assertEquals(emptyList<String>(), ScheduleUi.dayPlan(rows, monday, zone).map { it.row.schedule.id })
    }

    @Test fun lifecycleLabels() {
        assertEquals(ScheduleLifecycle.ACTIVE, ScheduleUi.lifecycle(row("a", 9), monday))
        assertEquals(ScheduleLifecycle.DISABLED, ScheduleUi.lifecycle(row("a", 9, enabled = false), monday))
        assertEquals(ScheduleLifecycle.NOT_STARTED, ScheduleUi.lifecycle(row("a", 9, start = monday.plusDays(1)), monday))
        assertEquals(ScheduleLifecycle.FINISHED, ScheduleUi.lifecycle(row("a", 9, end = monday.minusDays(1)), monday))
        assertEquals(ScheduleLifecycle.ACTIVE, ScheduleUi.lifecycle(row("a", 9, end = monday), monday))
    }

    @Test fun splitSortsByTimeAndPutsFinishedLast() {
        val rows = listOf(row("late", 22), row("old", 6, end = monday.minusDays(3)), row("early", 7), row("off", 5, enabled = false))
        val (active, disabled) = ScheduleUi.split(rows, monday)
        assertEquals(listOf("early", "late", "old"), active.map { it.schedule.id })
        assertEquals(listOf("off"), disabled.map { it.schedule.id })
    }

    @Test fun reminderProblemPriority() {
        val ok = ReminderStatus(notificationsPermitted = true, notificationsEnabled = true, channelEnabled = true, exactAlarms = true)
        assertNull(ScheduleUi.reminderProblem(ok, permissionDenied = false))
        assertEquals(ReminderProblem.PERMISSION_NEEDED,
            ScheduleUi.reminderProblem(ok.copy(notificationsPermitted = false, exactAlarms = false), permissionDenied = false))
        assertEquals(ReminderProblem.PERMISSION_DENIED,
            ScheduleUi.reminderProblem(ok.copy(notificationsPermitted = false), permissionDenied = true))
        assertEquals(ReminderProblem.NOTIFICATIONS_OFF, ScheduleUi.reminderProblem(ok.copy(notificationsEnabled = false), false))
        assertEquals(ReminderProblem.CHANNEL_OFF, ScheduleUi.reminderProblem(ok.copy(channelEnabled = false), false))
        assertEquals(ReminderProblem.INEXACT, ScheduleUi.reminderProblem(ok.copy(exactAlarms = false), false))
    }
}
