package kz.aiu.dariq.ui.today

import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.domain.DoseHistory
import kz.aiu.dariq.domain.DoseState
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

data class TodayPlan(
    val items: List<HistoryItem>,
    /** The intake to act on now, or else the next one today. */
    val focus: HistoryItem?,
    val taken: Int,
    val skipped: Int,
    val open: Int,
    val upcoming: Int,
)

object TodayUi {
    /**
     * Today's intakes in time order. Unrecorded states are derived again from [now], because the
     * history flow only emits when the database changes and the clock moves on its own.
     */
    fun plan(history: List<HistoryItem>, now: Instant, zone: ZoneId): TodayPlan {
        val today = now.atZone(zone).toLocalDate()
        val items = history.filter { it.entry.scheduledAt.atZone(zone).toLocalDate() == today }
            .map { item ->
                if (item.entry.state in UNRECORDED) item.copy(entry = item.entry.copy(state = DoseHistory.derivedState(item.entry.scheduledAt, now)))
                else item
            }
            .sortedBy { it.entry.scheduledAt }
        fun count(vararg states: DoseState) = items.count { it.entry.state in states }
        return TodayPlan(
            items = items,
            focus = items.firstOrNull { it.entry.state == DoseState.DUE }
                ?: items.firstOrNull { it.entry.state == DoseState.UPCOMING },
            taken = count(DoseState.TAKEN),
            skipped = count(DoseState.SKIPPED, DoseState.MISSED),
            open = count(DoseState.DUE, DoseState.UNMARKED),
            upcoming = count(DoseState.UPCOMING),
        )
    }

    /** Hours and minutes until [at], rounded up to a whole minute; zero once the time has come. */
    fun remaining(at: Instant, now: Instant): Pair<Long, Long> {
        val seconds = Duration.between(now, at).seconds.coerceAtLeast(0)
        val minutes = (seconds + 59) / 60
        return minutes / 60 to minutes % 60
    }

    private val UNRECORDED = setOf(DoseState.UPCOMING, DoseState.DUE, DoseState.UNMARKED)
}
