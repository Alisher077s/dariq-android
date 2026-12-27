package kz.aiu.dariq.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DoseHistoryTest {
    private val zone = ZoneId.of("Asia/Almaty")
    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private fun log(schedule: String, time: String, status: DoseStatus) =
        RecordedDose("log-$schedule-$time", schedule, at(time), status, if (status == DoseStatus.TAKEN) at(time).plusSeconds(120) else null)

    @Test fun emptyHistoryHasNoAdherence() {
        val summary = DoseHistory.summarize(emptyList(), LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-27"), zone)
        assertEquals(7, summary.days.size)
        assertEquals(0, summary.planned)
        assertNull(summary.adherencePercent)
    }

    @Test fun futureIntakeIsNeverMarkedMissed() {
        val now = at("2026-12-23T08:00")
        val entries = DoseHistory.merge(listOf(Occurrence("a", at("2026-12-23T09:00"))), emptyList(), now)
        assertEquals(DoseState.UPCOMING, entries.single().state)
    }

    @Test fun pastIntakeIsDueThenUnmarked() {
        val occurrence = Occurrence("a", at("2026-12-23T09:00"))
        assertEquals(DoseState.DUE, DoseHistory.merge(listOf(occurrence), emptyList(), at("2026-12-23T10:59")).single().state)
        assertEquals(DoseState.UNMARKED, DoseHistory.merge(listOf(occurrence), emptyList(), at("2026-12-23T11:01")).single().state)
    }

    @Test fun recordedActionOverridesExpectedState() {
        val now = at("2026-12-23T20:00")
        val expected = listOf(Occurrence("a", at("2026-12-23T09:00")), Occurrence("b", at("2026-12-23T12:00")))
        val logs = listOf(log("a", "2026-12-23T09:00", DoseStatus.TAKEN), log("b", "2026-12-23T12:00", DoseStatus.SKIPPED))
        val entries = DoseHistory.merge(expected, logs, now)
        assertEquals(listOf(DoseState.SKIPPED, DoseState.TAKEN), entries.map { it.state })
        assertEquals(at("2026-12-23T09:02"), entries.last().actualAt)
    }

    @Test fun logWithoutCurrentRuleIsKept() {
        // The schedule was edited or archived after the dose was marked.
        val entries = DoseHistory.merge(emptyList(), listOf(log("old", "2026-12-20T07:00", DoseStatus.TAKEN)), at("2026-12-23T00:00"))
        assertEquals(DoseState.TAKEN, entries.single().state)
    }

    @Test fun dailyAndWeeklyCounts() {
        val now = at("2026-12-24T12:00")
        val rule = ScheduleRule(9, 0, Weekdays.ALL, LocalDate.parse("2026-12-21"), null, zone)
        val expected = OccurrenceCalculator.range(mapOf("a" to rule), at("2026-12-21T00:00"), at("2026-12-28T00:00"))
        val logs = listOf(log("a", "2026-12-21T09:00", DoseStatus.TAKEN), log("a", "2026-12-22T09:00", DoseStatus.SKIPPED),
            log("a", "2026-12-24T09:00", DoseStatus.TAKEN))
        val week = DoseHistory.summarize(DoseHistory.merge(expected, logs, now), LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-27"), zone)
        assertEquals(7, week.planned)
        assertEquals(2, week.taken)
        assertEquals(1, week.skipped)
        assertEquals(1, week.unmarked) // 23 December
        assertEquals(3, week.days.sumOf { it.upcoming }) // 25..27 December
        assertEquals(50, week.adherencePercent) // 2 taken of 4 due
        val wednesday = week.days.first { it.date == LocalDate.parse("2026-12-23") }
        assertEquals(1, wednesday.unmarked)
        assertEquals(0, wednesday.taken)
    }

    @Test fun dayBoundaryUsesDisplayZone() {
        // 23:30 Almaty on the 23rd is 18:30 UTC, still the 23rd; 00:30 on the 24th belongs to the 24th.
        val entries = listOf(DoseEntry("a", at("2026-12-23T23:30"), DoseState.TAKEN), DoseEntry("a", at("2026-12-24T00:30"), DoseState.TAKEN))
        val summary = DoseHistory.summarize(entries, LocalDate.parse("2026-12-23"), LocalDate.parse("2026-12-24"), zone)
        assertEquals(listOf(1, 1), summary.days.map { it.taken })
    }

    @Test fun wireStatusMapping() {
        assertEquals(DoseStatus.TAKEN, DoseStatus.fromWire("taken"))
        assertEquals(DoseStatus.MISSED, DoseStatus.fromWire("missed"))
        assertNull(DoseStatus.fromWire("Принято"))
    }
}
