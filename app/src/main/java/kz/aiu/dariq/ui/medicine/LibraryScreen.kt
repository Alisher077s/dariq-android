package kz.aiu.dariq.ui.medicine

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.ScheduleRow
import kz.aiu.dariq.design.*
import kz.aiu.dariq.tr

/**
 * The account's saved medicines from Room. Filtering and sorting happen in memory on the
 * list the ViewModel already emits; removal goes through the same ViewModel call as details.
 */
@Composable
fun LibraryScreen(saved: List<Medicine>, schedules: List<ScheduleRow>, onOpen: (Medicine) -> Unit,
    onFind: () -> Unit, onRemove: (Medicine) -> Unit, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.NAME) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val locale = LocalConfiguration.current.locales[0]
    val counts = remember(schedules) {
        schedules.groupingBy { it.schedule.medicineId }.eachCount()
    }
    val shown = remember(saved, query, sort, counts, locale) { filterLibrary(saved, query, sort, counts, locale) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenTitle(tr("Мои препараты"), Modifier.contentWidth(),
                subtitle = if (saved.isNotEmpty()) stringResource(R.string.med_library_count, saved.size) else null)
        }
        if (saved.isEmpty()) {
            item {
                EmptyState(stringResource(R.string.med_library_empty_title), stringResource(R.string.med_library_empty_message),
                    Modifier.contentWidth().testTag("library-empty"), glyph = Glyph.Bookmark,
                    actionLabel = tr("Найти препарат"), onAction = onFind)
            }
            return@LazyColumn
        }
        item {
            val clear = stringResource(R.string.med_clear_query)
            OutlinedTextField(query, { query = it.take(MedicineUi.MAX_QUERY) }, Modifier.contentWidth(),
                label = { Text(stringResource(R.string.med_library_search)) }, singleLine = true,
                leadingIcon = { DariqGlyph(Glyph.Search) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }, Modifier.semantics { contentDescription = clear }) {
                        DariqGlyph(Glyph.Close, size = 18.dp) } }
                } else null)
        }
        item {
            Row(Modifier.contentWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(LibrarySort.NAME to R.string.med_sort_name, LibrarySort.RECENT to R.string.med_sort_recent,
                    LibrarySort.SCHEDULED to R.string.med_sort_scheduled).forEach { (option, label) ->
                    FilterChip(selected = sort == option, onClick = { sort = option },
                        label = { Text(stringResource(label)) },
                        leadingIcon = if (sort == option) { { DariqGlyph(Glyph.Check, size = 16.dp) } } else null)
                }
            }
        }
        if (shown.isEmpty()) item {
            EmptyState(tr("Ничего не найдено"), stringResource(R.string.med_library_no_match, query.trim()),
                Modifier.contentWidth(), glyph = Glyph.Search)
        }
        items(shown, key = { it.id }) { medicine ->
            MedicineCard(medicine, onOpen, Modifier.contentWidth().animateItem(), saved = false,
                schedules = counts[medicine.id] ?: 0, onRemove = { removing = medicine.id })
        }
    }
    val target = saved.find { it.id == removing }
    if (target != null) {
        val linked = counts[target.id] ?: 0
        ConfirmationDialog(stringResource(R.string.med_remove_title),
            if (linked > 0) stringResource(R.string.med_remove_text_schedules, linked) else stringResource(R.string.med_remove_text_plain),
            tr("Убрать"), onConfirm = { removing = null; onRemove(target) }, onDismiss = { removing = null })
    }
}
