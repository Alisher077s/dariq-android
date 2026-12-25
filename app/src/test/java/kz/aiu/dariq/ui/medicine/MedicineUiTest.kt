package kz.aiu.dariq.ui.medicine

import kz.aiu.dariq.SearchState
import kz.aiu.dariq.data.Medicine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedicineUiTest {
    private fun med(id: String, name: String, generic: String = "", ingredients: String = "", updatedAt: Long = 0) =
        Medicine(id, name, generic, "Synthetic Labs", ingredients, "", "", "", updatedAt = updatedAt)

    @Test fun emptyQueryIsIdle() {
        assertEquals(SearchUi.Idle, MedicineUi.searchUi(SearchState()))
    }

    @Test fun loadingWinsOverOldResults() {
        val state = SearchState("ibuprofen", listOf(med("1", "Advil")), loading = true)
        assertEquals(SearchUi.Loading, MedicineUi.searchUi(state))
    }

    @Test fun resultsAndNothingFound() {
        val found = listOf(med("1", "Advil"))
        assertEquals(SearchUi.Results(found), MedicineUi.searchUi(SearchState("advil", found)))
        assertEquals(SearchUi.Empty, MedicineUi.searchUi(SearchState("zzz", emptyList(), message = "Ничего не найдено")))
    }

    @Test fun failuresKeepCachedResults() {
        val cached = listOf(med("1", "Advil"))
        val offline = SearchState("advil", cached, message = "Нет связи с OpenFDA. Показаны доступные данные из кэша.")
        assertEquals(SearchUi.Failed(SearchProblem.OFFLINE, cached), MedicineUi.searchUi(offline))
        val limited = SearchState("advil", emptyList(), message = "Слишком много запросов к OpenFDA. Показаны данные из кэша.")
        assertEquals(SearchUi.Failed(SearchProblem.RATE_LIMITED, emptyList()), MedicineUi.searchUi(limited))
        val server = SearchState("advil", emptyList(), message = "Ошибка запроса OpenFDA. Показаны доступные данные из кэша.")
        assertEquals(SearchUi.Failed(SearchProblem.SERVER, emptyList()), MedicineUi.searchUi(server))
    }

    @Test fun queryValidation() {
        assertEquals(QueryProblem.BLANK, MedicineUi.queryProblem("   "))
        assertEquals(QueryProblem.TOO_LONG, MedicineUi.queryProblem("a".repeat(MedicineUi.MAX_QUERY + 1)))
        assertNull(MedicineUi.queryProblem("  ibuprofen  "))
        assertNull(MedicineUi.queryProblem(" " + "a".repeat(MedicineUi.MAX_QUERY) + " "))
    }

    @Test fun previewUsesFirstNonEmptyLine() {
        assertEquals("Ibuprofen 200 mg", MedicineUi.preview("\n  Ibuprofen 200 mg \nsecond"))
        assertEquals("a".repeat(10) + "…", MedicineUi.preview("a".repeat(20), max = 10))
        assertEquals("", MedicineUi.preview(""))
    }

    @Test fun libraryFiltersByNameGenericAndIngredient() {
        val list = listOf(med("1", "Advil", "ibuprofen"), med("2", "Tylenol", "acetaminophen"),
            med("3", "Combo", ingredients = "IBUPROFEN 200 mg"))
        assertEquals(listOf("1", "3"), filterLibrary(list, "ibu", LibrarySort.NAME).map { it.id })
        assertEquals(listOf("2"), filterLibrary(list, " tylenol ", LibrarySort.NAME).map { it.id })
        assertEquals(emptyList<String>(), filterLibrary(list, "aspirin", LibrarySort.NAME).map { it.id })
    }

    @Test fun librarySortOrders() {
        val list = listOf(med("1", "bravo", updatedAt = 10), med("2", "Alpha", updatedAt = 5), med("3", "charlie", updatedAt = 20))
        assertEquals(listOf("2", "1", "3"), filterLibrary(list, "", LibrarySort.NAME).map { it.id })
        assertEquals(listOf("3", "1", "2"), filterLibrary(list, "", LibrarySort.RECENT).map { it.id })
        assertEquals(listOf("3", "2", "1"),
            filterLibrary(list, "", LibrarySort.SCHEDULED, mapOf("3" to 2, "2" to 1)).map { it.id })
    }
}
