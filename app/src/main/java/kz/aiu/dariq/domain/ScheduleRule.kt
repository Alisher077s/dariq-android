package kz.aiu.dariq.domain

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure description of when a schedule repeats. It has no Android or Room types,
 * so every rule can be checked with a fixed clock and zone in JVM tests.
 *
 * Times are wall-clock times in [zone]: 09:00 Asia/Almaty stays 09:00 Almaty time
 * even if the phone later moves to another zone. Weekdays follow ISO-8601
 * (Monday = 1 .. Sunday = 7), the same numbering as the Go sync contract.
 */
data class ScheduleRule(
    val hour: Int,
    val minute: Int,
    val weekdays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val zone: ZoneId,
    val enabled: Boolean = true,
)

object Weekdays {
    val ALL: Set<DayOfWeek> = DayOfWeek.entries.toSet()
    const val ALL_MASK = 0b111_1111

    /** Bit (n - 1) is set for ISO day n. Stored in Room as a single integer. */
    fun toMask(days: Set<DayOfWeek>): Int = days.fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }

    fun fromMask(mask: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filterTo(sortedSetOf()) { mask and (1 shl (it.value - 1)) != 0 }

    fun toIso(days: Set<DayOfWeek>): List<Int> = days.map { it.value }.sorted()

    fun fromIso(values: List<Int>): Set<DayOfWeek> {
        require(values.all { it in 1..7 }) { "Weekday must be 1..7" }
        return values.mapTo(sortedSetOf()) { DayOfWeek.of(it) }
    }
}

enum class ScheduleError { DOSAGE_EMPTY, DOSAGE_TOO_LONG, TIME_INVALID, NO_WEEKDAYS, END_BEFORE_START, ZONE_INVALID }

object ScheduleValidation {
    const val MAX_DOSAGE = 200

    /**
     * Validates user input before anything is written. The dosage is free text copied
     * from a specialist's prescription; the app never computes or suggests a dose.
     */
    fun validate(
        dosage: String, hour: Int, minute: Int, weekdays: Set<DayOfWeek>,
        startDate: LocalDate, endDate: LocalDate?, zoneId: String,
    ): List<ScheduleError> = buildList {
        val text = dosage.trim()
        if (text.isEmpty()) add(ScheduleError.DOSAGE_EMPTY)
        if (text.codePointCount(0, text.length) > MAX_DOSAGE) add(ScheduleError.DOSAGE_TOO_LONG)
        if (hour !in 0..23 || minute !in 0..59) add(ScheduleError.TIME_INVALID)
        if (weekdays.isEmpty()) add(ScheduleError.NO_WEEKDAYS)
        if (endDate != null && endDate.isBefore(startDate)) add(ScheduleError.END_BEFORE_START)
        if (parseZone(zoneId) == null) add(ScheduleError.ZONE_INVALID)
    }

    fun parseZone(id: String): ZoneId? = try { ZoneId.of(id) } catch (_: DateTimeException) { null }
}
