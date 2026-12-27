package kz.aiu.dariq.ui.medicine

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.SearchState
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.design.*
import kz.aiu.dariq.tr

/**
 * OpenFDA search with one state per outcome: idle, loading, results, nothing found, and the
 * three failure kinds. A failure keeps matching labels from the device cache visible.
 */
@Composable
fun SearchScreen(state: SearchState, onSearch: (String) -> Unit, onOpen: (Medicine) -> Unit,
    savedIds: Set<String>, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf(state.query) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val problem = MedicineUi.queryProblem(query)
    val ui = MedicineUi.searchUi(state)
    fun submit() {
        touched = true
        if (problem == null && !state.loading) { focus.clearFocus(); onSearch(query.trim()) }
    }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle(tr("Поиск препарата"), Modifier.contentWidth()) }
        item {
            val errorText = when {
                problem == QueryProblem.TOO_LONG -> pluralStringResource(R.plurals.med_query_too_long, MedicineUi.MAX_QUERY, MedicineUi.MAX_QUERY)
                problem == QueryProblem.BLANK && touched -> stringResource(R.string.med_query_blank)
                else -> null
            }
            val clear = stringResource(R.string.med_clear_query)
            OutlinedTextField(value = query, onValueChange = { query = it.take(MedicineUi.MAX_QUERY + 20) },
                modifier = Modifier.contentWidth().testTag("medicine-query")
                    .then(if (errorText != null) Modifier.semantics { error(errorText) } else Modifier),
                label = { Text(tr("Название или вещество")) },
                placeholder = { Text(stringResource(R.string.med_query_hint)) },
                leadingIcon = { DariqGlyph(Glyph.Search) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = ""; touched = false }, Modifier.semantics { contentDescription = clear }) {
                        DariqGlyph(Glyph.Close, size = 18.dp) } }
                } else null,
                isError = errorText != null,
                supportingText = { Text(errorText ?: "${query.trim().length} / ${MedicineUi.MAX_QUERY}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }))
        }
        item {
            DariqActionButton(tr("Найти в OpenFDA"), ::submit, Modifier.contentWidth(),
                enabled = problem == null && !state.loading, loading = state.loading, glyph = Glyph.Search)
        }
        item { NoticeBanner(tr("Источник: OpenFDA, США. Данные справочные и могут отличаться от инструкций в Казахстане. Следуйте назначению специалиста."),
            Modifier.contentWidth(), Glyph.Info, StateTone.Neutral) }
        item {
            AnimatedContent(ui, contentKey = { it::class }, transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "search state") { shown ->
                Box(Modifier.contentWidth()) { SearchStatus(shown, retry = { onSearch(state.query) }) }
            }
        }
        val list = when (ui) {
            is SearchUi.Results -> ui.medicines
            is SearchUi.Failed -> ui.cached
            else -> emptyList()
        }
        if (list.isNotEmpty()) item {
            SectionHeader(if (ui is SearchUi.Failed) stringResource(R.string.med_cached_count, list.size)
                else stringResource(R.string.med_results_count, list.size), Modifier.contentWidth())
        }
        items(list, key = { it.id }) { medicine ->
            MedicineCard(medicine, onOpen, Modifier.contentWidth().animateItem(), saved = medicine.id in savedIds)
        }
    }
}

@Composable
private fun SearchStatus(ui: SearchUi, retry: () -> Unit) {
    when (ui) {
        SearchUi.Idle -> EmptyState(stringResource(R.string.med_idle_title), stringResource(R.string.med_idle_message),
            glyph = Glyph.Pill)
        SearchUi.Loading -> LoadingState(Modifier.testTag("search-loading"))
        SearchUi.Empty -> EmptyState(tr("Ничего не найдено"), stringResource(R.string.med_empty_message), glyph = Glyph.Search)
        is SearchUi.Failed -> {
            val (title, message) = when (ui.reason) {
                SearchProblem.OFFLINE -> R.string.med_offline_title to R.string.med_offline_message
                SearchProblem.RATE_LIMITED -> R.string.med_rate_title to R.string.med_rate_message
                SearchProblem.SERVER -> R.string.med_server_title to R.string.med_server_message
            }
            val extra = if (ui.cached.isEmpty()) " " + stringResource(R.string.med_no_cache) else ""
            ErrorState(stringResource(message) + extra, retry, Modifier.testTag("search-error"), title = stringResource(title))
        }
        is SearchUi.Results -> Unit
    }
}
