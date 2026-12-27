package kz.aiu.dariq.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kz.aiu.dariq.R
import kz.aiu.dariq.SearchState
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.ui.UiFixtures.medicine
import kz.aiu.dariq.ui.UiFixtures.str
import kz.aiu.dariq.ui.UiFixtures.tr
import kz.aiu.dariq.ui.medicine.MedicineCard
import kz.aiu.dariq.ui.medicine.MedicineDetailsScreen
import kz.aiu.dariq.ui.medicine.SearchScreen
import kz.aiu.dariq.ui.theme.DariQTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Scenarios 5–8: search states come from SearchState, so OpenFDA is never called. */
class MedicineUiTest {
    @get:Rule val compose = createComposeRule()

    private fun search(state: SearchState, onSearch: (String) -> Unit = {}) = compose.setContent {
        DariQTheme(darkTheme = false) { SearchScreen(state, onSearch, onOpen = {}, savedIds = emptySet()) }
    }

    @Test fun searchShowsLoading() {
        search(SearchState(query = "test", loading = true))
        compose.onNodeWithTag("search-loading").assertExists()
    }

    @Test fun emptyQueryShowsMessageAndDoesNotSearch() {
        var searched = false
        search(SearchState()) { searched = true }
        compose.onNodeWithTag("medicine-query").performImeAction()
        compose.onNodeWithText(str(R.string.med_query_blank)).assertIsDisplayed()
        assertEquals(false, searched)
    }

    @Test fun networkErrorOffersRetry() {
        val queries = mutableListOf<String>()
        search(SearchState(query = "test", message = "Нет связи с OpenFDA. Показаны доступные данные из кэша.")) { queries += it }
        compose.onNodeWithTag("search-error").assertExists()
        compose.onNodeWithText(str(R.string.design_retry)).performClick()
        assertEquals(listOf("test"), queries)
    }

    @Test fun nothingFoundIsExplained() {
        search(SearchState(query = "zzz", results = emptyList(), message = "Ничего не найдено"))
        compose.onNodeWithText(tr("Ничего не найдено")).assertIsDisplayed()
    }

    @Test fun medicineCardOpensDetails() {
        var opened: Medicine? = null
        val m = medicine()
        compose.setContent { DariQTheme(darkTheme = false) { MedicineCard(m, onOpen = { opened = it }) } }
        compose.onNodeWithText(m.name).performClick()
        assertEquals(m.id, opened?.id)
    }

    @Test fun detailsShowNameAndScheduleAction() {
        val m = medicine()
        var add = 0
        compose.setContent {
            DariQTheme(darkTheme = false) {
                MedicineDetailsScreen(m, saved = true, scheduleCount = 0, signedIn = true, onBack = {}, onSave = {},
                    onAddSchedule = { add++ }, onOpenSchedules = {})
            }
        }
        compose.onNode(hasText(m.name) and isHeading()).assertExists()
        compose.onNodeWithTag("add-schedule").performScrollTo().performClick()
        assertEquals(1, add)
    }
}
