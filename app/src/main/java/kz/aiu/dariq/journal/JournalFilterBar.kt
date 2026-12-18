package kz.aiu.dariq.journal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.tr

@Composable
internal fun JournalFilterBar(filter: JournalFilter, sources: List<String>, change: (JournalFilter) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Все", "Казахстан", "Препараты", "Безопасность", "Здоровье", "Сохранённое").forEach { category ->
                FilterChip(selected = filter.category == category,
                    onClick = { change(filter.copy(category = category)) }, label = { Text(tr(category)) })
            }
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.hide_filters else R.string.show_filters))
        }
        if (expanded) {
            OutlinedTextField(filter.query, { change(filter.copy(query = it)) }, Modifier.fillMaxWidth(),
                label = { Text(tr("Поиск в журнале")) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { menu = true }) { Text(filter.source ?: tr("Все источники")) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        (listOf<String?>(null) + sources).forEach { source ->
                            DropdownMenuItem(text = { Text(source ?: tr("Все источники")) }, onClick = {
                                change(filter.copy(source = source)); menu = false
                            })
                        }
                    }
                }
                TextButton(onClick = { change(filter.copy(newestFirst = !filter.newestFirst)) }) {
                    Text(tr(if (filter.newestFirst) "Сначала новые" else "Сначала старые"))
                }
            }
        }
    }
}
