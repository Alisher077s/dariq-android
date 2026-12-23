package kz.aiu.dariq.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Canonical statuses shared with the Go API (`taken`, `skipped`, `missed`). */
enum class DoseStatus(val wire: String) {
    TAKEN("taken"), SKIPPED("skipped"), MISSED("missed");

    companion object {
        fun fromWire(value: String): DoseStatus? = entries.firstOrNull { it.wire == value }
    }
}

/**
 * What the UI shows for one intake. Only TAKEN, SKIPPED and MISSED come from a real
 * user action stored in dose_logs. The rest are derived and never written to the
 * database, so the app does not invent marks.
 */
enum class DoseState { TAKEN, SKIPPED, MISSED, UPCOMING, DUE, UNMARKED }

/** A recorded action, independent of Room so the logic is testable on the JVM. */
data class RecordedDose(val id: String, val scheduleId: String, val scheduledAt: Instant,
    val status: DoseStatus, val actualAt: Instant?)

data class DoseEntry(val scheduleId: String, val scheduledAt: Instant, val state: DoseState,
    val actualAt: Instant? = null, val logId: String? = null)

data class DaySummary(val date: LocalDate, val planned: Int, val taken: Int, val skipped: Int,
    val missed: Int, val unmarked: Int, val upcoming: Int) {
    /** Intakes whose time has passed and that have a result or should have had one. */
    val due: Int get() = taken + skipped + missed + unmarked
}

data class PeriodSummary(val days: List<DaySummary>) {
    val taken get() = days.sumOf { it.taken }
    val skipped get() = days.sumOf { it.skipped }
    val missed get() = days.sumOf { it.missed }
    val unmarked get() = days.sumOf { it.unmarked }
    val planned get() = days.sumOf { it.planned }
    /** Null when nothing was due yet, so an empty week does not show 0 %. */
    val adherencePercent: Int? get() {
        val due = days.sumOf { it.due }
        return if (due == 0) null else Math.round(taken * 100.0 / due).toInt()
    }
}

object DoseHistory {
    /** An intake stays "due" this long before it is shown as unmarked. */
    val DUE_WINDOW: Duration = Duration.ofHours(2)

    /**
     * Joins expected intakes with recorded actions. A log without a matching expected
     * intake (schedule edited or archived later) is still shown, so history keeps its meaning.
     */
    fun merge(expected: List<Occurrence>, logs: List<RecordedDose>, now: Instant): List<DoseEntry> {
        val byKey = logs.associateBy { it.scheduleId to it.scheduledAt }
        val entries = expected.map { occurrence ->
            val log = byKey[occurrence.scheduleId to occurrence.at]
            if (log != null) log.toEntry()
            else DoseEntry(occurrence.scheduleId, occurrence.at, derivedState(occurrence.at, now))
        }
        val expectedKeys = expected.mapTo(HashSet()) { it.scheduleId to it.at }
        val orphans = logs.filter { (it.scheduleId to it.scheduledAt) !in expectedKeys }.map { it.toEntry() }
        return (entries + orphans).sortedWith(compareByDescending<DoseEntry> { it.scheduledAt }.thenBy { it.scheduleId })
    }

    fun derivedState(at: Instant, now: Instant): DoseState = when {
        at.isAfter(now) -> DoseState.UPCOMING
        Duration.between(at, now) <= DUE_WINDOW -> DoseState.DUE
        else -> DoseState.UNMARKED
    }

    /** Groups entries by calendar day in [zone]; every day of the range is present, even if empty. */
    fun summarize(entries: List<DoseEntry>, from: LocalDate, toInclusive: LocalDate, zone: ZoneId): PeriodSummary {
        require(!toInclusive.isBefore(from)) { "Range end is before start" }
        val grouped = entries.groupBy { it.scheduledAt.atZone(zone).toLocalDate() }
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(toInclusive) }.map { date ->
            val day = grouped[date].orEmpty()
            fun count(state: DoseState) = day.count { it.state == state }
            DaySummary(date, planned = day.size, taken = count(DoseState.TAKEN), skipped = count(DoseState.SKIPPED),
                missed = count(DoseState.MISSED), unmarked = count(DoseState.UNMARKED),
                upcoming = count(DoseState.UPCOMING) + count(DoseState.DUE))
        }.toList()
        return PeriodSummary(days)
    }

    private fun RecordedDose.toEntry() = DoseEntry(scheduleId, scheduledAt, when (status) {
        DoseStatus.TAKEN -> DoseState.TAKEN
        DoseStatus.SKIPPED -> DoseState.SKIPPED
        DoseStatus.MISSED -> DoseState.MISSED
    }, actualAt, id)
}
