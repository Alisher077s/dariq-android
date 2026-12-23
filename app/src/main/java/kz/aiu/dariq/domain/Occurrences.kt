package kz.aiu.dariq.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** One expected intake: a schedule plus the exact instant it is due. */
data class Occurrence(val scheduleId: String, val at: Instant) {
    /** Stable key for notifications, PendingIntents and the dose_logs unique index. */
    val key: String get() = "$scheduleId@${at.toEpochMilli()}"
}

/**
 * Computes expected intakes. Every function receives `now` or explicit bounds instead
 * of reading the system clock, so tests are deterministic.
 *
 * Daylight saving: a time that falls into a spring-forward gap is moved forward by the
 * length of the gap (02:30 becomes 03:30), a time inside an autumn overlap uses the
 * earlier offset. This is [java.time.LocalDateTime.atZone] behaviour and gives exactly
 * one occurrence per scheduled day.
 */
object OccurrenceCalculator {
    /** The intake on [date] in the rule's own zone, or null when that day is not active. */
    fun on(rule: ScheduleRule, date: LocalDate): ZonedDateTime? {
        if (!rule.enabled || rule.weekdays.isEmpty()) return null
        if (rule.endDate != null && rule.endDate.isBefore(rule.startDate)) return null
        if (date.isBefore(rule.startDate)) return null
        if (rule.endDate != null && date.isAfter(rule.endDate)) return null
        if (date.dayOfWeek !in rule.weekdays) return null
        return date.atTime(LocalTime.of(rule.hour, rule.minute)).atZone(rule.zone)
    }

    /** First intake strictly after [now], or null when the schedule has no future intakes. */
    fun next(rule: ScheduleRule, now: Instant): Instant? {
        if (!rule.enabled || rule.weekdays.isEmpty()) return null
        val today = now.atZone(rule.zone).toLocalDate()
        // One day back covers DST/offset edge cases where yesterday's slot is still ahead.
        var date = maxOf(today.minusDays(1), rule.startDate)
        // Eight days from the first possible day always contain every weekday.
        val last = maxOf(today, rule.startDate).plusDays(8)
            .let { if (rule.endDate != null && rule.endDate.isBefore(it)) rule.endDate else it }
        while (!date.isAfter(last)) {
            on(rule, date)?.toInstant()?.let { if (it.isAfter(now)) return it }
            date = date.plusDays(1)
        }
        return null
    }

    /** All intakes with `from <= at < until`, sorted by time. */
    fun between(rule: ScheduleRule, from: Instant, until: Instant): List<Instant> {
        if (!until.isAfter(from)) return emptyList()
        val first = from.atZone(rule.zone).toLocalDate().minusDays(1)
        val last = until.atZone(rule.zone).toLocalDate().plusDays(1)
        val result = mutableListOf<Instant>()
        var date = maxOf(first, rule.startDate)
        while (!date.isAfter(last)) {
            if (rule.endDate != null && date.isAfter(rule.endDate)) break
            on(rule, date)?.toInstant()?.let { if (!it.isBefore(from) && it.isBefore(until)) result += it }
            date = date.plusDays(1)
        }
        return result
    }

    /** Intakes of several schedules on a calendar day as seen in [displayZone]. */
    fun day(rules: Map<String, ScheduleRule>, date: LocalDate, displayZone: ZoneId): List<Occurrence> {
        val from = date.atStartOfDay(displayZone).toInstant()
        val until = date.plusDays(1).atStartOfDay(displayZone).toInstant()
        return range(rules, from, until)
    }

    fun range(rules: Map<String, ScheduleRule>, from: Instant, until: Instant): List<Occurrence> =
        rules.flatMap { (id, rule) -> between(rule, from, until).map { Occurrence(id, it) } }
            .sortedWith(compareBy<Occurrence> { it.at }.thenBy { it.scheduleId })

    /** The soonest intake across schedules, for the "next dose" card. */
    fun next(rules: Map<String, ScheduleRule>, now: Instant): Occurrence? =
        rules.mapNotNull { (id, rule) -> next(rule, now)?.let { Occurrence(id, it) } }
            .minWithOrNull(compareBy<Occurrence> { it.at }.thenBy { it.scheduleId })
}
