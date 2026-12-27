package kz.aiu.dariq.ui.history

import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.domain.DaySummary
import kz.aiu.dariq.domain.DoseHistory
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.PeriodSummary
import java.time.LocalDate
import java.time.ZoneId

/** Status filter chips. OPEN covers intakes that are due or passed without a mark. */
enum class HistoryFilter { ALL, TAKEN, SKIPPED, OPEN, PLANNED }

object HistoryUi {
    fun matches(state: DoseState, filter: HistoryFilter): Boolean = when (filter) {
        HistoryFilter.ALL -> true
        HistoryFilter.TAKEN -> state == DoseState.TAKEN
        HistoryFilter.SKIPPED -> state == DoseState.SKIPPED || state == DoseState.MISSED
        HistoryFilter.OPEN -> state == DoseState.DUE || state == DoseState.UNMARKED
        HistoryFilter.PLANNED -> state == DoseState.UPCOMING
    }

    /** Items of [day] (or every day when null) that match [filter], newest first as the ViewModel sends them. */
    fun filter(items: List<HistoryItem>, day: LocalDate?, filter: HistoryFilter, zone: ZoneId): List<HistoryItem> =
        items.filter { item ->
            (day == null || item.entry.scheduledAt.atZone(zone).toLocalDate() == day) && matches(item.entry.state, filter)
        }

    /** Groups by calendar day in [zone], keeping the incoming order inside each day. */
    fun byDay(items: List<HistoryItem>, zone: ZoneId): Map<LocalDate, List<HistoryItem>> =
        items.groupByTo(LinkedHashMap()) { it.entry.scheduledAt.atZone(zone).toLocalDate() }

    /** Counts for one day computed by the domain summary, so the numbers match the weekly card. */
    fun daySummary(items: List<HistoryItem>, day: LocalDate, zone: ZoneId): DaySummary =
        DoseHistory.summarize(items.map { it.entry }, day, day, zone).days.single()

    /** True when the week has nothing planned and nothing recorded: show an empty state, not zeros. */
    fun isEmpty(summary: PeriodSummary): Boolean = summary.days.all { it.planned == 0 }

    /** Days that can be picked in the filter: today and the 13 days before, the ViewModel's range. */
    fun pickableDays(today: LocalDate): List<LocalDate> = (0L..13L).map { today.minusDays(it) }
}
