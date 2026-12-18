package kz.aiu.dariq.journal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.tr

@Composable
fun JournalScreen(vm: JournalViewModel) {
    val articles by vm.articles.collectAsState(initial = emptyList())
    val sync by vm.sync.collectAsState()
    var category by rememberSaveable { mutableStateOf("Все") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var newest by rememberSaveable { mutableStateOf(true) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var limit by rememberSaveable(category) { mutableIntStateOf(12) }
    val current = articles.find { it.link == selected }
    BackHandler(selected != null) { selected = null }
    if (current != null) {
        JournalReader(current, sync.updatedAt, { selected = null }, { vm.bookmark(current) })
        return
    }
    val filter = JournalFilter(category, source, query, newest)
    val filtered = remember(articles, filter) { filterArticles(articles, filter) }
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= limit - 2 }
    }
    LaunchedEffect(nearEnd, filtered.size) {
        if (nearEnd && limit < filtered.size) limit += 12
    }
    LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column {
                Text(tr("Медицинский журнал"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(tr("Новости и материалы из официальных источников"),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            JournalFilterBar(filter, articles.map { it.source }.distinct().sorted()) {
                category = it.category
                source = it.source
                query = it.query
                newest = it.newestFirst
                limit = 12
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (sync.failed) tr("Нет обновления · показан кэш") else if (sync.updatedAt > 0)
                    stringResource(R.string.journal_updated, articleDate(sync.updatedAt)) else tr("Ещё не обновлялось"),
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = vm::refresh, enabled = !sync.loading) { Text(tr("Обновить")) }
            }
        }
        if (sync.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (filtered.isEmpty() && !sync.loading) item {
            Text(tr(if (category == "Сохранённое") "Сохраните материал, чтобы читать его офлайн."
                else "Материалов пока нет. Подключитесь к сети и обновите журнал."),
                style = MaterialTheme.typography.bodyLarge)
        }
        items(filtered.take(limit), key = { it.link }) { article ->
            val featured = article.link == filtered.firstOrNull()?.link && category != "Сохранённое"
            Box(Modifier.animateItem()) {
                ArticleCard(article, featured, sync.updatedAt, { selected = article.link }, { vm.bookmark(article) })
            }
        }
    }
}
