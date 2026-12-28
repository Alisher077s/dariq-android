package kz.aiu.dariq.ui.medicine

import kz.aiu.dariq.ui.theme.DariqTheme
import kz.aiu.dariq.data.catalog.NddaCatalog
import kz.aiu.dariq.KazakhstanCatalogFailure
import kz.aiu.dariq.KazakhstanCatalogState
import kz.aiu.dariq.BuildConfig
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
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
    savedIds: Set<String>, modifier: Modifier = Modifier, onToggleSaved: ((Medicine, Boolean) -> Unit)? = null,
    kazakhstanCatalog: KazakhstanCatalogState = KazakhstanCatalogState(), onSearchKazakhstan: (String) -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf(state.query) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val problem = MedicineUi.queryProblem(query)
    val ui = MedicineUi.searchUi(state)
    var kazakhstan by rememberSaveable { mutableStateOf(false) }
    var maker by rememberSaveable(state.query) { mutableStateOf<String?>(null) }
    var substance by rememberSaveable(state.query) { mutableStateOf<String?>(null) }
    var route by rememberSaveable(state.query) { mutableStateOf<String?>(null) }
    fun submit() {
        touched = true
        if (problem == null && !state.loading && !kazakhstanCatalog.loading) {
            focus.clearFocus()
            if (kazakhstan) onSearchKazakhstan(query.trim()) else onSearch(query.trim())
        }
    }
    val openFdaList = when (ui) {
        is SearchUi.Results -> ui.medicines
        is SearchUi.Failed -> ui.cached
        else -> emptyList()
    }
    val activeCatalog = if (kazakhstanCatalog.query.equals(query.trim(), ignoreCase = true)) kazakhstanCatalog
        else KazakhstanCatalogState()
    val list = if (kazakhstan) activeCatalog.results else openFdaList
    val shown = if (kazakhstan) list else MedicineUi.refine(list, maker, substance, route)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val errorText = when {
                problem == QueryProblem.TOO_LONG -> pluralStringResource(R.plurals.med_query_too_long, MedicineUi.MAX_QUERY, MedicineUi.MAX_QUERY)
                problem == QueryProblem.BLANK && touched -> stringResource(R.string.med_query_blank)
                else -> null
            }
            val clear = stringResource(R.string.med_clear_query)
            val hero = DariqTheme.colors
            Column(Modifier.contentWidth().heroBackground().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.search_hero_title), Modifier.semantics { heading() }, color = hero.onHero,
                    style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.search_hero_text), color = hero.onHeroMuted, style = MaterialTheme.typography.bodyMedium)
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    OutlinedTextField(value = query, onValueChange = { query = it.take(MedicineUi.MAX_QUERY + 20) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).testTag("medicine-query")
                            .then(if (errorText != null) Modifier.semantics { error(errorText) } else Modifier),
                        label = { Text(tr("Название или вещество")) },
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
            }
        }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.contentWidth().height(IntrinsicSize.Min)) {
                listOf(false to R.string.source_openfda, true to R.string.source_kz).forEachIndexed { index, (kz, label) ->
                    SegmentedButton(kazakhstan == kz, onClick = { kazakhstan = kz }, shape = SegmentedButtonDefaults.itemShape(index, 2),
                        modifier = Modifier.fillMaxHeight().testTag(if (kz) "source-kz" else "source-openfda")) {
                        Text(stringResource(label))
                    }
                }
            }
        }
        if (kazakhstan) {
            item { KazakhstanNotice(activeCatalog, Modifier.contentWidth()) }
            if (BuildConfig.DEBUG) item(key = "kz-market-demo") {
                PharmacyDemoCard(Modifier.contentWidth().animateItem())
            }
            item {
                DariqActionButton(stringResource(R.string.kz_search), ::submit,
                    Modifier.contentWidth(), enabled = problem == null && !activeCatalog.loading,
                    loading = activeCatalog.loading, glyph = Glyph.Search)
            }
            if (activeCatalog.searched && activeCatalog.failure == null && list.isEmpty() && !activeCatalog.loading) {
                item { EmptyState(stringResource(R.string.kz_empty_title), stringResource(R.string.kz_empty_text),
                    Modifier.contentWidth(), Glyph.Search) }
            }
            items(shown, key = { it.id }) { medicine ->
                MedicineCard(medicine, onOpen, Modifier.contentWidth().animateItem(), saved = medicine.id in savedIds,
                    onToggleSaved = onToggleSaved?.let { toggle -> { value -> toggle(medicine, value) } })
            }
        }
        else {
            item {
                DariqActionButton(tr("Найти в OpenFDA"), ::submit, Modifier.contentWidth(),
                    enabled = problem == null && !state.loading, loading = state.loading, glyph = Glyph.Search)
            }
            if (list.size > 1) item(key = "filters") {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.contentWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterMenu(stringResource(R.string.filter_maker), MedicineUi.options(list) { it.manufacturer }, maker) { maker = it }
                    FilterMenu(stringResource(R.string.filter_substance), MedicineUi.options(list) { it.generic }, substance) { substance = it }
                    FilterMenu(stringResource(R.string.filter_route), MedicineUi.options(list) { it.route }, route) { route = it }
                }
            }
            item { NoticeBanner(tr("Источник: OpenFDA, США. Данные справочные и могут отличаться от инструкций в Казахстане. Следуйте назначению специалиста."),
                Modifier.contentWidth(), Glyph.Info, StateTone.Info) }
            item {
                AnimatedContent(ui, contentKey = { it::class }, transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "search state") { status ->
                    Box(Modifier.contentWidth()) { SearchStatus(status, retry = { onSearch(state.query) }) }
                }
            }
            if (list.isNotEmpty()) item {
                SectionHeader(when {
                    shown.size != list.size -> stringResource(R.string.filter_count, shown.size, list.size)
                    ui is SearchUi.Failed -> stringResource(R.string.med_cached_count, list.size)
                    else -> stringResource(R.string.med_results_count, list.size)
                }, Modifier.contentWidth())
            }
            if (list.isNotEmpty() && shown.isEmpty()) item {
                EmptyState(stringResource(R.string.filter_none), null, Modifier.contentWidth(), Glyph.Search,
                    stringResource(R.string.filter_reset)) { maker = null; substance = null; route = null }
            }
            items(shown, key = { it.id }) { medicine ->
                MedicineCard(medicine, onOpen, Modifier.contentWidth().animateItem(), saved = medicine.id in savedIds,
                    onToggleSaved = onToggleSaved?.let { toggle -> { value -> toggle(medicine, value) } })
            }
        }
    }
}

@Composable
private fun FilterMenu(title: String, options: List<String>, selected: String?, pick: (String?) -> Unit) {
    if (options.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected != null, onClick = { open = true },
            label = { Text(selected?.let { "$title: $it" } ?: title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 240.dp)) })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.filter_all)) }, onClick = { pick(null); open = false })
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = { pick(option); open = false })
            }
        }
    }
}

@Composable
private fun KazakhstanNotice(state: KazakhstanCatalogState, modifier: Modifier) {
    val links = LocalUriHandler.current
    Surface(modifier.testTag("kz-notice"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        val title = when (state.failure) {
            KazakhstanCatalogFailure.NOT_CONFIGURED -> R.string.kz_not_configured_title
            KazakhstanCatalogFailure.UNAVAILABLE -> R.string.kz_unavailable_title
            null -> if (state.searched && state.results.isNotEmpty()) R.string.kz_results_source else R.string.kz_title
        }
        val message = when (state.failure) {
            KazakhstanCatalogFailure.NOT_CONFIGURED -> R.string.kz_not_configured_text
            KazakhstanCatalogFailure.UNAVAILABLE -> R.string.kz_unavailable_text
            null -> if (state.searched && state.results.isNotEmpty()) R.string.kz_results_text else R.string.kz_text
        }
        val body = stringResource(message) + if (state.results.isNotEmpty()) " " + stringResource(R.string.kz_cached_hint) else ""
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
            StateBlock(Glyph.Info, stringResource(title), body, Modifier.fillMaxWidth(), StateTone.Info,
                stringResource(R.string.kz_open), { runCatching { links.openUri(NddaCatalog.officialUrl) } })
            Text(stringResource(R.string.kz_market_note), Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { runCatching { links.openUri("https://i-teka.kz/") } },
                modifier = Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.kz_market_link))
            }
        }
    }
}

/** A debug-only sample that demonstrates the future offer layout without inventing real listings. */
@Composable
private fun PharmacyDemoCard(modifier: Modifier = Modifier) {
    val links = LocalUriHandler.current
    val colors = DariqTheme.colors
    Surface(modifier.testTag("kz-market-demo"), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.kz_demo_title), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                Surface(color = colors.infoContainer, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.kz_demo_badge), Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium, color = colors.onInfoContainer)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.width(82.dp).height(104.dp).background(
                    Brush.linearGradient(listOf(colors.heroStart, colors.heroMiddle)), MaterialTheme.shapes.medium)
                    .padding(8.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    DariqGlyph(Glyph.Pill, tint = colors.onHero, size = 30.dp)
                    Text("DariQ", color = colors.onHero, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(R.string.kz_demo_art), color = colors.onHeroMuted,
                        style = MaterialTheme.typography.labelSmall)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.kz_demo_product), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.kz_demo_product_note), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider()
            DemoOfferRow(stringResource(R.string.kz_demo_pharmacy_a), stringResource(R.string.kz_demo_price_a))
            DemoOfferRow(stringResource(R.string.kz_demo_pharmacy_b), stringResource(R.string.kz_demo_price_b))
            DemoOfferRow(stringResource(R.string.kz_demo_pharmacy_c), stringResource(R.string.kz_demo_price_c))
            Text(stringResource(R.string.kz_demo_disclaimer), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { runCatching { links.openUri("https://i-teka.kz/") } },
                modifier = Modifier.align(androidx.compose.ui.Alignment.End)) {
                Text(stringResource(R.string.kz_market_link))
            }
        }
    }
}

@Composable
private fun DemoOfferRow(name: String, price: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(price, style = MaterialTheme.typography.titleSmall, color = DariqTheme.colors.info)
    }
}

@Composable
private fun SearchStatus(ui: SearchUi, retry: () -> Unit) {
    when (ui) {
        SearchUi.Idle -> EmptyState(stringResource(R.string.med_idle_title), stringResource(R.string.med_idle_message),
            glyph = Glyph.Pill)
        SearchUi.Loading -> SkeletonList(Modifier.testTag("search-loading"))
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
