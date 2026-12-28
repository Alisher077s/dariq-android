package kz.aiu.dariq.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.R
import kz.aiu.dariq.SearchState
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.domain.DoseEntry
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.journal.SafetyTips
import kz.aiu.dariq.profile.AdminSummary
import kz.aiu.dariq.profile.AdminUserCard
import kz.aiu.dariq.ui.UiFixtures.medicine
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.medicine.SearchScreen
import kz.aiu.dariq.ui.theme.DariQTheme
import kz.aiu.dariq.ui.today.TodayScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RedesignUiTest {
    @get:Rule val compose = createComposeRule()

    private val noon = LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
    private fun intake(id: String, hours: Long, state: DoseState) =
        HistoryItem(DoseEntry(id, noon.plusSeconds(hours * 3600), state), "Тестовый препарат $id", "1 тестовая доза")

    @Test fun todayShowsStatusesInWordsAndMarksTheDueIntake() {
        val marks = mutableListOf<Pair<String, DoseStatus>>()
        compose.setContent {
            DariQTheme(darkTheme = false) {
                TodayScreen(listOf(intake("А", -4, DoseState.TAKEN), intake("Б", 0, DoseState.DUE), intake("В", 6, DoseState.UPCOMING)),
                    null, { item, status -> marks += item.entry.scheduleId to status }, {}, {}, {}, {}, clock = { noon })
            }
        }
        compose.onNodeWithText(str(R.string.today_due)).assertIsDisplayed()
        compose.onNodeWithContentDescription(str(R.string.today_progress_desc, 1, 3)).assertExists()
        compose.onNode(hasText(str(R.string.hist_mark_taken)) and hasClickAction()).performClick()
        assertEquals(listOf("Б" to DoseStatus.TAKEN), marks)
        compose.onNodeWithTag("today").performScrollToNode(hasText(str(R.string.hist_state_upcoming)))
    }

    @Test fun emptyDayLeadsToSearchWithoutAdvice() {
        var find = 0
        compose.setContent {
            DariQTheme(darkTheme = false) { TodayScreen(emptyList(), null, { _, _ -> }, {}, {}, {}, { find++ }, clock = { noon }) }
        }
        compose.onNodeWithText(str(R.string.today_add)).performClick()
        assertEquals(1, find)
    }

    @Test fun heartOnAResultSavesWithoutOpeningIt() {
        val saved = mutableListOf<Boolean>()
        var opened: Medicine? = null
        val m = medicine()
        compose.setContent {
            DariQTheme(darkTheme = false) {
                SearchScreen(SearchState("test", listOf(m)), {}, { opened = it }, emptySet(), onToggleSaved = { _, value -> saved += value })
            }
        }
        compose.onNodeWithContentDescription(str(R.string.fav_toggle, m.name)).performScrollTo().performClick()
        assertEquals(listOf(true), saved)
        assertEquals(null, opened)
    }

    @Test fun kazakhstanTabExplainsTheBlockerAndShowsNoData() {
        compose.setContent {
            DariQTheme(darkTheme = false) { SearchScreen(SearchState("test", listOf(medicine())), {}, {}, emptySet()) }
        }
        compose.onNodeWithTag("source-kz").performClick()
        compose.onNodeWithTag("kz-notice").assertExists()
        compose.onNodeWithText(medicine().name).assertDoesNotExist()
        compose.onNodeWithTag("kz-market-demo").assertExists()
        compose.onNodeWithText(str(R.string.kz_demo_disclaimer)).assertExists()
    }

    @Test fun onlyOrdinaryAccountsOfferBlocking() {
        var toggled = 0
        compose.setContent {
            DariQTheme(darkTheme = false) {
                androidx.compose.foundation.layout.Column {
                    AdminUserCard(AdminSummary("1", "user@example.test", "Test", "User", "user", true), false, {}, { toggled++ })
                    AdminUserCard(AdminSummary("2", "admin@example.test", "Test", "Admin", "admin"), false, {}, { toggled++ })
                }
            }
        }
        compose.onNodeWithText(str(R.string.admin_blocked)).assertExists()
        compose.onAllNodesWithTag("toggle-block").assertCountEquals(1)
        compose.onNodeWithTag("toggle-block").performClick()
        assertEquals(1, toggled)
    }

    @Test fun bundledTipsCarryTheirSourceAndDates() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val json = context.assets.open("safety_tips.json").bufferedReader().use { it.readText() }
        listOf("ru", "kk", "en").forEach { language ->
            val tips = SafetyTips.parse(json, language)
            assertEquals(21, tips.size)
            tips.forEach {
                assertTrue(it.url.startsWith("https://"))
                assertTrue(it.text.isNotBlank() && it.category.isNotBlank() && it.source.isNotBlank())
                assertEquals(LocalDate.parse("2026-12-28"), it.checkedOn)
            }
            assertTrue(tips.any { it.url.contains("gov.kz") })
            assertEquals(tips[1], SafetyTips.ofDay(tips, LocalDate.of(2026, 1, 1)))
            assertEquals(tips[2], SafetyTips.ofDay(tips, LocalDate.of(2026, 1, 2)))
        }
    }
}
