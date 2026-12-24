package kz.aiu.dariq.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.R
import kz.aiu.dariq.domain.DoseEntry
import kz.aiu.dariq.domain.DoseHistory
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.UiFixtures.today
import kz.aiu.dariq.ui.UiFixtures.zone
import kz.aiu.dariq.ui.history.HistoryScreen
import kz.aiu.dariq.ui.theme.DariQTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalTime

/** Scenario 14: history shows the records it is given, with text for every status. */
class HistoryUiTest {
    @get:Rule val compose = createComposeRule()

    private fun at(daysAgo: Long, hour: Int) = today.minusDays(daysAgo).atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant()
    private fun item(daysAgo: Long, hour: Int, state: DoseState, id: String) =
        HistoryItem(DoseEntry(id, at(daysAgo, hour), state), "Тестовый препарат $id", "Тестовая запись")

    private val items = listOf(item(1, 9, DoseState.TAKEN, "a"), item(1, 21, DoseState.SKIPPED, "b"), item(2, 9, DoseState.UNMARKED, "c"))

    private fun show(list: List<HistoryItem>, onMark: (HistoryItem, DoseStatus) -> Unit = { _, _ -> }) {
        val week = DoseHistory.summarize(list.map { it.entry }, today.minusDays(6), today, zone)
        compose.setContent {
            DariQTheme(darkTheme = false) {
                HistoryScreen(list, week, weekOffset = 0, onWeek = {}, onMark = onMark, onOpenSchedule = {})
            }
        }
    }

    @Test fun historyShowsRecordsWithStatusText() {
        show(items)
        compose.onNodeWithText("Тестовый препарат a").performScrollTo().assertIsDisplayed()
        // The skipped record's own row carries its name and the status as text.
        compose.onNode(hasText("Тестовый препарат b", substring = true) and hasText(str(R.string.hist_state_skipped)))
            .assertExists()
        compose.onNodeWithTag("weekly-stats").assertExists()
    }

    @Test fun statusFilterHidesOtherRecords() {
        show(items)
        compose.onNode(hasText(str(R.string.hist_filter_taken)) and hasAnyAncestor(hasTestTag("history-filters"))).performClick()
        compose.onNodeWithText("Тестовый препарат a").assertExists()
        compose.onNodeWithText("Тестовый препарат b").assertDoesNotExist()
    }

    @Test fun unmarkedDoseCanBeMarked() {
        val marks = mutableListOf<Pair<String, DoseStatus>>()
        show(items) { item, status -> marks += item.entry.scheduleId to status }
        val desc = str(R.string.hist_mark_taken_desc, "Тестовый препарат c", UiFormats(java.util.Locale.getDefault(), zone).time(at(2, 9)))
        // The record may be outside the lazy list's composed window, so scroll the list to it first.
        compose.onNodeWithTag("history-screen").performScrollToNode(hasContentDescription(desc))
        compose.onNodeWithContentDescription(desc).performClick()
        assertEquals(listOf("c" to DoseStatus.TAKEN), marks)
    }

    @Test fun emptyHistoryHasAnExplanation() {
        show(emptyList())
        compose.onNodeWithTag("history-empty").assertExists()
        compose.onNodeWithText(str(R.string.stats_empty)).assertExists()
    }
}
