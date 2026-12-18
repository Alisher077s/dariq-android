package kz.aiu.dariq.journal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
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
                val colors = MaterialTheme.colorScheme
                val accent = when (category) {
                    "Безопасность" -> colors.tertiary
                    "Препараты" -> colors.primary
                    else -> colors.secondary
                }
                val container = when (category) {
                    "Безопасность" -> colors.tertiaryContainer
                    "Препараты" -> colors.primaryContainer
                    else -> colors.secondaryContainer
                }
                val onContainer = when (category) {
                    "Безопасность" -> colors.onTertiaryContainer
                    "Препараты" -> colors.onPrimaryContainer
                    else -> colors.onSecondaryContainer
                }
                FilterChip(selected = filter.category == category,
                    onClick = { change(filter.copy(category = category)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = container, selectedLabelColor = onContainer),
                    label = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (category != "Все") Box(Modifier.size(7.dp).background(accent, CircleShape))
                            Text(tr(category))
                        }
                    })
            }
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(if (expanded) R.string.hide_filters else R.string.show_filters))
        }
        AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
}
