package kz.aiu.dariq.ui.today

import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.domain.DoseEntry
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.ui.medicine.MedicineUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TodayUiTest {
    private val zone = ZoneId.of("Asia/Almaty")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()
    private fun item(id: String, time: String, state: DoseState) = HistoryItem(DoseEntry(id, at(time), state), id, "")

    @Test fun planKeepsOnlyTodayInTimeOrder() {
        val plan = TodayUi.plan(listOf(
            item("late", "2026-12-28T20:00", DoseState.UPCOMING),
            item("yesterday", "2026-12-27T08:00", DoseState.UNMARKED),
            item("early", "2026-12-28T08:00", DoseState.TAKEN),
        ), at("2026-12-28T12:00"), zone)
        assertEquals(listOf("early", "late"), plan.items.map { it.entry.scheduleId })
        assertEquals("late", plan.focus?.entry?.scheduleId)
        assertEquals(1, plan.taken)
        assertEquals(1, plan.upcoming)
    }

    @Test fun anIntakeThatBecameDueIsRecognisedWithoutADatabaseChange() {
        // The stored state still says "upcoming"; the clock has passed it.
        val plan = TodayUi.plan(listOf(item("noon", "2026-12-28T12:00", DoseState.UPCOMING)), at("2026-12-28T12:05"), zone)
        assertEquals(DoseState.DUE, plan.focus?.entry?.state)
        assertEquals(1, plan.open)
        assertEquals(0, plan.upcoming)
    }

    @Test fun recordedMarksAreNeverRederived() {
        val plan = TodayUi.plan(listOf(item("a", "2026-12-28T08:00", DoseState.SKIPPED)), at("2026-12-28T07:00"), zone)
        assertEquals(DoseState.SKIPPED, plan.items.single().entry.state)
        assertEquals(1, plan.skipped)
        assertNull(plan.focus)
    }

    @Test fun remainingTimeRoundsUpAndStopsAtZero() {
        assertEquals(2L to 15L, TodayUi.remaining(at("2026-12-28T14:15"), at("2026-12-28T12:00")))
        assertEquals(0L to 1L, TodayUi.remaining(at("2026-12-28T12:00:30"), at("2026-12-28T12:00")))
        assertEquals(0L to 0L, TodayUi.remaining(at("2026-12-28T11:00"), at("2026-12-28T12:00")))
    }

    @Test fun resultFiltersCombineAndIgnoreCase() {
        fun medicine(id: String, maker: String, generic: String, route: String) =
            Medicine(id, id, generic, maker, "", "", "", "", route = route)
        val all = listOf(medicine("1", "Alpha", "x", "ORAL"), medicine("2", "alpha", "y", "TOPICAL"), medicine("3", "Beta", "x", ""))
        assertEquals(listOf("Alpha", "Beta"), MedicineUi.options(all) { it.manufacturer })
        assertEquals(listOf("ORAL", "TOPICAL"), MedicineUi.options(all) { it.route })
        assertEquals(listOf("1", "2"), MedicineUi.refine(all, "ALPHA", null, null).map { it.id })
        assertEquals(listOf("1"), MedicineUi.refine(all, "Alpha", "x", "oral").map { it.id })
        assertEquals(3, MedicineUi.refine(all, null, null, null).size)
    }
}
