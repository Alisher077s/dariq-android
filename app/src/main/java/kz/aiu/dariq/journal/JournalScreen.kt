package kz.aiu.dariq.journal

import kz.aiu.dariq.ui.theme.DariqTheme
import kz.aiu.dariq.ui.rememberUiFormats
import kz.aiu.dariq.design.contentWidth
import kz.aiu.dariq.design.ScreenTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.tr
import kz.aiu.dariq.design.DariqRefreshButton
import kz.aiu.dariq.design.LoadingCard
import kz.aiu.dariq.design.EmptyState
import kz.aiu.dariq.design.ErrorState
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.NoticeBanner
import kz.aiu.dariq.design.StateTone
import kz.aiu.dariq.design.heroBackground

@Composable
fun JournalScreen(vm: JournalViewModel) {
    val articles by vm.articles.collectAsState(initial = emptyList())
    val sync by vm.sync.collectAsState()
    JournalContent(articles, sync, vm::refresh, vm::bookmark)
}

/** The journal without its ViewModel, so UI tests can supply articles without RSS. */
@Composable
fun JournalContent(articles: List<Article>, sync: JournalSyncState, onRefresh: () -> Unit, onBookmark: (Article) -> Unit) {
    var category by rememberSaveable { mutableStateOf("Все") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var newest by rememberSaveable { mutableStateOf(true) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var limit by rememberSaveable(category) { mutableIntStateOf(12) }
    val current = articles.find { it.link == selected }
    BackHandler(selected != null) { selected = null }
    if (current != null) {
        JournalReader(current, sync.updatedAt, { selected = null }, { onBookmark(current) })
        return
    }
    val filter = JournalFilter(category, source, query, newest)
    val filtered = remember(articles, filter) { filterArticles(articles, filter) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    val tip = remember(language) { SafetyTips.today(context, language) }
    val nearEnd by remember {
        derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= limit - 2 }
    }
    LaunchedEffect(nearEnd, filtered.size) {
        if (nearEnd && limit < filtered.size) limit += 12
    }
    LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ScreenTitle(tr("Медицинский журнал"), Modifier.contentWidth(), stringResource(R.string.journal_subtitle)) }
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (sync.updatedAt > 0)
                    stringResource(R.string.journal_updated, articleDate(sync.updatedAt)) else tr("Ещё не обновлялось"),
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                DariqRefreshButton(sync.loading, onRefresh)
            }
        }
        if (sync.failedSources.isNotEmpty() && !sync.loading) item(key = "partial") {
            NoticeBanner(stringResource(R.string.journal_partial, sync.failedSources.joinToString(", ")),
                Modifier.testTag("journal-partial"), Glyph.CloudOff, StateTone.Warning)
        }
        if (sync.failed && articles.isNotEmpty() && !sync.loading) item(key = "offline") {
            NoticeBanner(stringResource(R.string.journal_offline), Modifier.testTag("journal-offline"), Glyph.CloudOff,
                StateTone.Warning, stringResource(R.string.design_retry), onRefresh)
        }
        if (sync.loading) item { if (filtered.isEmpty()) LoadingCard() else LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (filtered.isEmpty() && !sync.loading) item(key = "empty") {
            val saved = category == "Сохранённое"
            when {
                articles.isEmpty() && sync.failed -> ErrorState(stringResource(R.string.journal_failed_message), onRefresh,
                    Modifier.testTag("journal-error"), title = stringResource(R.string.journal_failed_title))
                saved && query.isBlank() && source == null -> EmptyState(stringResource(R.string.journal_saved_empty_title),
                    tr("Сохраните материал, чтобы читать его офлайн."), Modifier.testTag("journal-empty"), Glyph.Bookmark)
                articles.isEmpty() -> EmptyState(stringResource(R.string.journal_empty_title),
                    tr("Материалов пока нет. Подключитесь к сети и обновите журнал."), Modifier.testTag("journal-empty"),
                    Glyph.CloudOff, stringResource(R.string.design_retry), onRefresh)
                else -> EmptyState(stringResource(R.string.journal_no_match_title), stringResource(R.string.journal_no_match_message),
                    Modifier.testTag("journal-empty"), Glyph.Search, stringResource(R.string.journal_reset_filters)) {
                    category = "Все"; source = null; query = ""; limit = 12
                }
            }
        }
        val visible = filtered.take(limit)
        visible.firstOrNull()?.let { lead ->
            item(key = lead.link) {
                Box(Modifier.animateItem()) {
                    ArticleCard(lead, category != "Сохранённое", sync.updatedAt, { selected = lead.link }, { onBookmark(lead) })
                }
            }
        }
        if (tip != null && category == "Все" && query.isBlank()) item(key = "tip") { TipCard(tip) }
        items(visible.drop(1), key = { it.link }) { article ->
            Box(Modifier.animateItem()) {
                ArticleCard(article, false, sync.updatedAt, { selected = article.link }, { onBookmark(article) })
            }
        }
    }
}

/** A localized daily habit card with a direct link to the official source. */
@Composable
private fun TipCard(tip: SafetyTip) {
    val links = LocalUriHandler.current
    val formats = rememberUiFormats()
    val colors = DariqTheme.colors
    Column(Modifier.fillMaxWidth().heroBackground().testTag("safety-tip").padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.tip_title), style = MaterialTheme.typography.labelLarge,
            color = colors.onHeroMuted, modifier = Modifier.semantics { heading() })
        Surface(color = colors.onHero.copy(alpha = .14f), shape = MaterialTheme.shapes.small) {
            Text(tip.category, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelMedium, color = colors.onHero)
        }
        Text(tip.text, style = MaterialTheme.typography.titleMedium, color = colors.onHero)
        Text(stringResource(R.string.tip_source, tip.source, formats.date(tip.checkedOn)),
            style = MaterialTheme.typography.labelSmall, color = colors.onHeroMuted)
        Text(stringResource(R.string.tip_general_note), style = MaterialTheme.typography.bodySmall,
            color = colors.onHeroMuted)
        TextButton(onClick = { runCatching { links.openUri(tip.url) } }, contentPadding = PaddingValues(0.dp)) {
            Text(stringResource(R.string.tip_open), color = colors.onHero)
        }
    }
}
