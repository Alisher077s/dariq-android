package kz.aiu.dariq.ui.medicine

import kz.aiu.dariq.SearchState
import kz.aiu.dariq.data.Medicine
import java.util.Locale

/** The OpenFDA search, as the screen draws it. Built from [SearchState] without extra requests. */
sealed interface SearchUi {
    data object Idle : SearchUi
    data object Loading : SearchUi
    data class Results(val medicines: List<Medicine>) : SearchUi
    data object Empty : SearchUi
    /** The request failed; [cached] are matching labels already stored on the phone. */
    data class Failed(val reason: SearchProblem, val cached: List<Medicine>) : SearchUi
}

enum class SearchProblem { OFFLINE, RATE_LIMITED, SERVER }

enum class QueryProblem { BLANK, TOO_LONG }

object MedicineUi {
    /** OpenFDA names are short; a longer query is almost always pasted text. */
    const val MAX_QUERY = 80

    // DariqViewModel reports results as these keys; they double as string-table entries.
    private const val NOTHING_FOUND = "Ничего не найдено"
    private const val OFFLINE = "Нет связи с OpenFDA. Показаны доступные данные из кэша."
    private const val RATE_LIMITED = "Слишком много запросов к OpenFDA. Показаны данные из кэша."
    private const val SERVER = "Ошибка запроса OpenFDA. Показаны доступные данные из кэша."

    fun searchUi(state: SearchState): SearchUi = when {
        state.loading -> SearchUi.Loading
        state.message == OFFLINE -> SearchUi.Failed(SearchProblem.OFFLINE, state.results)
        state.message == RATE_LIMITED -> SearchUi.Failed(SearchProblem.RATE_LIMITED, state.results)
        state.message == SERVER -> SearchUi.Failed(SearchProblem.SERVER, state.results)
        state.query.isBlank() -> SearchUi.Idle
        state.results.isEmpty() || state.message == NOTHING_FOUND -> SearchUi.Empty
        else -> SearchUi.Results(state.results)
    }

    fun queryProblem(query: String): QueryProblem? = when {
        query.isBlank() -> QueryProblem.BLANK
        query.trim().length > MAX_QUERY -> QueryProblem.TOO_LONG
        else -> null
    }

    /** Distinct non-blank values of one field across [medicines], for a filter menu. */
    fun options(medicines: List<Medicine>, field: (Medicine) -> String): List<String> =
        medicines.map(field).filter(String::isNotBlank).distinctBy { it.lowercase(Locale.ROOT) }.sortedBy { it.lowercase(Locale.ROOT) }

    /** Keeps results that match every chosen filter; a null filter matches anything. */
    fun refine(medicines: List<Medicine>, manufacturer: String?, substance: String?, route: String?): List<Medicine> =
        medicines.filter { m ->
            (manufacturer == null || m.manufacturer.equals(manufacturer, ignoreCase = true)) &&
                (substance == null || m.generic.equals(substance, ignoreCase = true)) &&
                (route == null || m.route.equals(route, ignoreCase = true))
        }

    /** First non-empty line, trimmed to a preview length for cards. */
    fun preview(text: String, max: Int = 90): String {
        val line = text.lineSequence().map(String::trim).firstOrNull { it.isNotEmpty() }.orEmpty()
        return if (line.length <= max) line else line.take(max).trimEnd() + "…"
    }

    /** Label sections longer than this start collapsed on the details screen. */
    const val COLLAPSE_AFTER = 420
}

enum class LibrarySort { NAME, RECENT, SCHEDULED }

/**
 * Filters the user's library by name, generic name or ingredient and sorts it.
 * [scheduleCounts] maps a medicine id to its number of active schedules.
 */
fun filterLibrary(medicines: List<Medicine>, query: String, sort: LibrarySort,
    scheduleCounts: Map<String, Int> = emptyMap(), locale: Locale = Locale.ROOT): List<Medicine> {
    val text = query.trim().lowercase(locale)
    val matching = if (text.isEmpty()) medicines else medicines.filter { m ->
        listOf(m.name, m.generic, m.ingredients).any { it.lowercase(locale).contains(text) }
    }
    val byName = compareBy<Medicine> { it.name.lowercase(locale) }.thenBy { it.id }
    return when (sort) {
        LibrarySort.NAME -> matching.sortedWith(byName)
        LibrarySort.RECENT -> matching.sortedWith(compareByDescending<Medicine> { it.updatedAt }.then(byName))
        LibrarySort.SCHEDULED -> matching.sortedWith(
            compareByDescending<Medicine> { scheduleCounts[it.id] ?: 0 }.then(byName))
    }
}
