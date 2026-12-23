package kz.aiu.dariq.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class OccurrenceCalculatorTest {
    private val almaty = ZoneId.of("Asia/Almaty")
    private val berlin = ZoneId.of("Europe/Berlin")
    private val london = ZoneId.of("Europe/London")

    private fun rule(hour: Int = 9, minute: Int = 0, days: Set<java.time.DayOfWeek> = Weekdays.ALL,
        start: String = "2026-12-01", end: String? = null, zone: ZoneId = almaty, enabled: Boolean = true) =
        ScheduleRule(hour, minute, days, LocalDate.parse(start), end?.let(LocalDate::parse), zone, enabled)

    private fun at(text: String, zone: ZoneId = almaty): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()

    @Test fun nextIsTodayWhenTimeHasNotPassed() {
        assertEquals(at("2026-12-23T09:00"), OccurrenceCalculator.next(rule(), at("2026-12-23T08:59")))
    }

    @Test fun nextIsTomorrowWhenTimeHasPassed() {
        assertEquals(at("2026-12-24T09:00"), OccurrenceCalculator.next(rule(), at("2026-12-23T09:00")))
        assertEquals(at("2026-12-24T09:00"), OccurrenceCalculator.next(rule(), at("2026-12-23T15:00")))
    }

    @Test fun crossesMidnight() {
        val r = rule(hour = 0, minute = 5)
        assertEquals(at("2026-12-24T00:05"), OccurrenceCalculator.next(r, at("2026-12-23T23:59")))
        val late = rule(hour = 23, minute = 55)
        assertEquals(at("2026-12-23T23:55"), OccurrenceCalculator.next(late, at("2026-12-23T23:50")))
    }

    @Test fun selectedWeekdaysOnly() {
        // 2026-12-23 is a Wednesday.
        val r = rule(days = setOf(MONDAY, FRIDAY))
        assertEquals(at("2026-12-25T09:00"), OccurrenceCalculator.next(r, at("2026-12-23T10:00")))
        assertEquals(at("2026-12-28T09:00"), OccurrenceCalculator.next(r, at("2026-12-25T09:00")))
    }

    @Test fun endOfWeekWrapsToNextMonday() {
        val r = rule(days = setOf(MONDAY))
        assertEquals(at("2026-12-28T09:00"), OccurrenceCalculator.next(r, at("2026-12-27T23:00")))
        val sunday = rule(days = setOf(SUNDAY))
        assertEquals(at("2026-12-27T09:00"), OccurrenceCalculator.next(sunday, at("2026-12-21T09:00")))
    }

    @Test fun endOfMonthAndYear() {
        assertEquals(at("2027-02-01T09:00"), OccurrenceCalculator.next(rule(), at("2027-01-31T22:00")))
        assertEquals(at("2027-01-01T09:00"), OccurrenceCalculator.next(rule(), at("2026-12-31T10:00")))
    }

    @Test fun leapDay() {
        // 2028-02-29 is a Tuesday.
        val r = rule(days = setOf(TUESDAY), start = "2028-01-01")
        assertEquals(at("2028-02-29T09:00"), OccurrenceCalculator.next(r, at("2028-02-28T12:00")))
        val daily = rule(start = "2028-02-01")
        assertEquals(at("2028-03-01T09:00"), OccurrenceCalculator.next(daily, at("2028-02-29T10:00")))
    }

    @Test fun startDateInFutureIsRespected() {
        val r = rule(start = "2027-03-10")
        assertEquals(at("2027-03-10T09:00"), OccurrenceCalculator.next(r, at("2026-12-23T10:00")))
        assertNull(OccurrenceCalculator.on(r, LocalDate.parse("2027-03-09")))
    }

    @Test fun endDateStopsSchedule() {
        val r = rule(end = "2026-12-24")
        assertEquals(at("2026-12-24T09:00"), OccurrenceCalculator.next(r, at("2026-12-23T10:00")))
        assertNull(OccurrenceCalculator.next(r, at("2026-12-24T09:00")))
    }

    @Test fun endBeforeStartAndEmptyWeekdaysProduceNothing() {
        assertNull(OccurrenceCalculator.next(rule(start = "2026-12-20", end = "2026-12-10"), at("2026-12-01T00:00")))
        assertNull(OccurrenceCalculator.next(rule(days = emptySet()), at("2026-12-23T00:00")))
        assertTrue(OccurrenceCalculator.between(rule(days = emptySet()), at("2026-12-01T00:00"), at("2027-01-01T00:00")).isEmpty())
    }

    @Test fun disabledScheduleHasNoEvents() {
        assertNull(OccurrenceCalculator.next(rule(enabled = false), at("2026-12-23T00:00")))
        assertTrue(OccurrenceCalculator.day(mapOf("a" to rule(enabled = false)), LocalDate.parse("2026-12-23"), almaty).isEmpty())
    }

    @Test fun severalSchedulesOnOneDayHaveDistinctKeys() {
        val rules = mapOf("morning" to rule(hour = 8), "evening" to rule(hour = 20), "noon" to rule(hour = 12))
        val day = OccurrenceCalculator.day(rules, LocalDate.parse("2026-12-23"), almaty)
        assertEquals(listOf("morning", "noon", "evening"), day.map { it.scheduleId })
        assertEquals(3, day.map { it.key }.toSet().size)
        assertEquals(Occurrence("noon", at("2026-12-23T12:00")), OccurrenceCalculator.next(rules, at("2026-12-23T09:00")))
    }

    @Test fun weekRangeContainsSelectedDaysOnly() {
        val r = rule(days = setOf(MONDAY, WEDNESDAY, SATURDAY))
        val week = OccurrenceCalculator.between(r, at("2026-12-21T00:00"), at("2026-12-28T00:00"))
        assertEquals(listOf(at("2026-12-21T09:00"), at("2026-12-23T09:00"), at("2026-12-26T09:00")), week)
    }

    @Test fun deviceZoneChangeKeepsTheScheduledInstant() {
        // 09:00 in Almaty does not move when the phone switches to London time.
        val r = rule()
        val now = Instant.parse("2026-12-23T03:00:00Z")
        val next = OccurrenceCalculator.next(r, now)!!
        assertEquals(LocalDateTime.parse("2026-12-23T09:00"), next.atZone(almaty).toLocalDateTime())
        val londonDay = OccurrenceCalculator.day(mapOf("a" to r), LocalDate.parse("2026-12-23"), london)
        assertEquals(listOf(next), londonDay.map { it.at })
        assertEquals(next.atZone(london).toLocalDate(), LocalDate.parse("2026-12-23"))
    }

    @Test fun ruleZoneChangeMovesTheInstant() {
        val inAlmaty = OccurrenceCalculator.next(rule(), at("2026-12-23T00:00"))!!
        val inBerlin = OccurrenceCalculator.next(rule(zone = berlin), at("2026-12-23T00:00"))!!
        assertEquals(LocalDateTime.parse("2026-12-23T09:00"), inBerlin.atZone(berlin).toLocalDateTime())
        assertTrue(inBerlin.isAfter(inAlmaty))
    }

    @Test fun springForwardGapShiftsLater() {
        // Berlin skips 02:00-03:00 on 2027-03-28; 02:30 is taken as 03:30 CEST.
        val r = rule(hour = 2, minute = 30, zone = berlin, start = "2027-03-01")
        val day = OccurrenceCalculator.on(r, LocalDate.parse("2027-03-28"))!!
        assertEquals(Instant.parse("2027-03-28T01:30:00Z"), day.toInstant())
        assertEquals(1, OccurrenceCalculator.between(r, at("2027-03-28T00:00", berlin), at("2027-03-29T00:00", berlin)).size)
    }

    @Test fun fallBackOverlapUsesEarlierOffsetOnce() {
        // Berlin repeats 02:00-03:00 on 2027-10-31; the earlier (summer) offset is used once.
        val r = rule(hour = 2, minute = 30, zone = berlin, start = "2027-10-01")
        val events = OccurrenceCalculator.between(r, at("2027-10-31T00:00", berlin), at("2027-11-01T00:00", berlin))
        assertEquals(listOf(Instant.parse("2027-10-31T00:30:00Z")), events)
    }

    @Test fun weekdayMaskRoundTrip() {
        val days = setOf(MONDAY, WEDNESDAY, SUNDAY)
        assertEquals(0b100_0101, Weekdays.toMask(days))
        assertEquals(days, Weekdays.fromMask(Weekdays.toMask(days)))
        assertEquals(listOf(1, 3, 7), Weekdays.toIso(days))
        assertEquals(days, Weekdays.fromIso(listOf(7, 1, 3, 3)))
        assertEquals(Weekdays.ALL, Weekdays.fromMask(Weekdays.ALL_MASK))
    }
}
