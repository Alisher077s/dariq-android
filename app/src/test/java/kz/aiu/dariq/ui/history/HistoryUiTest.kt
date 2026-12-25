package kz.aiu.dariq.ui.history

import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.domain.DoseEntry
import kz.aiu.dariq.domain.DoseHistory
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.Occurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class HistoryUiTest {
    private val zone = ZoneId.of("Asia/Almaty")
    private val today = LocalDate.of(2026, 12, 24)

    private fun at(day: LocalDate, hour: Int) = LocalDateTime.of(day, java.time.LocalTime.of(hour, 0)).atZone(zone).toInstant()
    private fun item(day: LocalDate, hour: Int, state: DoseState, id: String = "s1") =
        HistoryItem(DoseEntry(id, at(day, hour), state), "Тестовый препарат", "Тестовая запись")

    private val items = listOf(
        item(today, 21, DoseState.UPCOMING),
        item(today, 9, DoseState.TAKEN),
        item(today.minusDays(1), 21, DoseState.UNMARKED),
        item(today.minusDays(1), 9, DoseState.SKIPPED),
        item(today.minusDays(2), 9, DoseState.MISSED),
    )

    @Test fun filtersByStatusGroup() {
        assertEquals(5, HistoryUi.filter(items, null, HistoryFilter.ALL, zone).size)
        assertEquals(listOf(DoseState.TAKEN), HistoryUi.filter(items, null, HistoryFilter.TAKEN, zone).map { it.entry.state })
        assertEquals(listOf(DoseState.SKIPPED, DoseState.MISSED),
            HistoryUi.filter(items, null, HistoryFilter.SKIPPED, zone).map { it.entry.state })
        assertEquals(listOf(DoseState.UNMARKED), HistoryUi.filter(items, null, HistoryFilter.OPEN, zone).map { it.entry.state })
        assertEquals(listOf(DoseState.UPCOMING), HistoryUi.filter(items, null, HistoryFilter.PLANNED, zone).map { it.entry.state })
    }

    @Test fun filtersByLocalDayNotUtcDay() {
        // 01:00 in Almaty is the previous day in UTC; it must still belong to the local day.
        val early = item(today, 1, DoseState.TAKEN, "early")
        val result = HistoryUi.filter(items + early, today, HistoryFilter.ALL, zone)
        assertEquals(3, result.size)
        assertTrue(result.any { it.entry.scheduleId == "early" })
    }

    @Test fun groupsByDayKeepingOrder() {
        val groups = HistoryUi.byDay(items, zone)
        assertEquals(listOf(today, today.minusDays(1), today.minusDays(2)), groups.keys.toList())
        assertEquals(listOf(21, 9), groups.getValue(today).map { it.entry.scheduledAt.atZone(zone).hour })
    }

    @Test fun daySummaryCountsUpcomingSeparately() {
        val summary = HistoryUi.daySummary(items, today, zone)
        assertEquals(1, summary.taken)
        assertEquals(1, summary.upcoming)
        assertEquals(1, summary.due)
    }

    @Test fun futureIntakeIsNeverMissed() {
        val now = at(today, 12)
        val future = DoseHistory.merge(listOf(Occurrence("s1", at(today, 21))), emptyList(), now)
        assertEquals(DoseState.UPCOMING, future.single().state)
        assertFalse(HistoryUi.matches(future.single().state, HistoryFilter.SKIPPED))
        assertFalse(HistoryUi.matches(future.single().state, HistoryFilter.OPEN))
    }

    @Test fun emptyWeekHasNoPercentage() {
        val week = DoseHistory.summarize(emptyList(), today.minusDays(3), today.plusDays(3), zone)
        assertTrue(HistoryUi.isEmpty(week))
        assertNull(week.adherencePercent)
        val onlyFuture = DoseHistory.summarize(listOf(items.first().entry), today.minusDays(3), today.plusDays(3), zone)
        assertFalse(HistoryUi.isEmpty(onlyFuture))
        assertNull(onlyFuture.adherencePercent)
    }

    @Test fun pickableDaysCoverTwoWeeksEndingToday() {
        val days = HistoryUi.pickableDays(today)
        assertEquals(14, days.size)
        assertEquals(today, days.first())
        assertEquals(today.minusDays(13), days.last())
    }
}
