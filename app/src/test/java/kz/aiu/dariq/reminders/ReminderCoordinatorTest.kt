package kz.aiu.dariq.reminders

import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.domain.Weekdays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ReminderCoordinatorTest {
    private val zone = ZoneId.of("Asia/Almaty")
    private val owner = "0123456789abcdef0123456789abcdef"
    private val now = LocalDateTime.parse("2026-12-23T08:00").atZone(zone).toInstant()

    /** Records the single alarm per schedule, like PendingIntents keyed by URI. */
    private class FakeScheduler(var exact: Boolean = true) : ReminderScheduler {
        val alarms = mutableMapOf<Pair<String, String>, Instant>()
        val cancelled = mutableListOf<String>()
        override fun schedule(owner: String, scheduleId: String, at: Instant): AlarmPrecision {
            alarms[owner to scheduleId] = at
            return if (exact) AlarmPrecision.EXACT else AlarmPrecision.INEXACT
        }
        override fun cancel(owner: String, scheduleId: String) {
            alarms.remove(owner to scheduleId); cancelled += scheduleId
        }
    }

    private fun schedule(id: String = "a", hour: Int = 9, enabled: Boolean = true, archived: Boolean = false,
        days: Set<DayOfWeek> = Weekdays.ALL) = Schedule(id = id, medicineId = "m", dosage = "1", hour = hour, minute = 0,
        weekdays = Weekdays.toMask(days), startDate = "2026-12-01", zoneId = zone.id, enabled = enabled, archived = archived)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()

    @Test fun createsAlarmForNextIntake() {
        val fake = FakeScheduler()
        ReminderCoordinator(fake, Clock.fixed(now, ZoneOffset.UTC)).refresh(owner, schedule())
        assertEquals(at("2026-12-23T09:00"), fake.alarms[owner to "a"])
    }

    @Test fun editReplacesTheOldAlarm() {
        val fake = FakeScheduler()
        val coordinator = ReminderCoordinator(fake, Clock.fixed(now, ZoneOffset.UTC))
        coordinator.refresh(owner, schedule(hour = 9))
        coordinator.refresh(owner, schedule(hour = 20))
        assertEquals(1, fake.alarms.size)
        assertEquals(at("2026-12-23T20:00"), fake.alarms[owner to "a"])
    }

    @Test fun disablingOrArchivingCancels() {
        val fake = FakeScheduler()
        val coordinator = ReminderCoordinator(fake, Clock.fixed(now, ZoneOffset.UTC))
        coordinator.refresh(owner, schedule())
        assertNull(coordinator.refresh(owner, schedule(enabled = false)))
        assertEquals(emptyMap<Pair<String, String>, Instant>(), fake.alarms)
        coordinator.refresh(owner, schedule())
        assertNull(coordinator.refresh(owner, schedule(archived = true)))
        assertEquals(listOf("a", "a"), fake.cancelled)
    }

    @Test fun restoreAfterRebootRegistersEverySchedule() {
        val fake = FakeScheduler()
        val planned = ReminderCoordinator(fake, Clock.fixed(now, ZoneOffset.UTC))
            .restore(owner, listOf(schedule("a", 9), schedule("b", 7, days = setOf(DayOfWeek.FRIDAY))))
        assertEquals(at("2026-12-23T09:00"), planned["a"])
        assertEquals(at("2026-12-25T07:00"), planned["b"])
        assertEquals(2, fake.alarms.size)
    }

    @Test fun restoreIsIdempotent() {
        val fake = FakeScheduler()
        val coordinator = ReminderCoordinator(fake, Clock.fixed(now, ZoneOffset.UTC))
        repeat(3) { coordinator.restore(owner, listOf(schedule())) }
        assertEquals(1, fake.alarms.size)
    }

    @Test fun afterFiringTheNextDayIsPlanned() {
        val fake = FakeScheduler()
        ReminderCoordinator(fake).refresh(owner, schedule(), after = at("2026-12-23T09:00"))
        assertEquals(at("2026-12-24T09:00"), fake.alarms[owner to "a"])
    }

    @Test fun clockMovedForwardSkipsPassedIntake() {
        val fake = FakeScheduler()
        ReminderCoordinator(fake, Clock.fixed(at("2026-12-23T10:30"), ZoneOffset.UTC)).refresh(owner, schedule())
        assertEquals(at("2026-12-24T09:00"), fake.alarms[owner to "a"])
    }

    @Test fun signOutRemovesOnlyThatAccount() {
        val fake = FakeScheduler()
        val other = "fedcba9876543210fedcba9876543210"
        val coordinator = ReminderCoordinator(fake, Clock.fixed(now, ZoneOffset.UTC))
        coordinator.refresh(owner, schedule("a"))
        coordinator.refresh(other, schedule("b"))
        coordinator.remove(owner, listOf("a"))
        assertEquals(setOf(other to "b"), fake.alarms.keys)
    }

    @Test fun deniedExactAccessStillSchedulesInexactly() {
        val fake = FakeScheduler(exact = false)
        ReminderCoordinator(fake, Clock.fixed(now, ZoneOffset.UTC)).refresh(owner, schedule())
        assertEquals(AlarmPrecision.INEXACT, fake.schedule(owner, "a", now))
        assertEquals(1, fake.alarms.size)
    }
}
