package kz.aiu.dariq.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.R
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.EmptyState
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.ScreenTitle
import kz.aiu.dariq.design.contentWidth
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.domain.PeriodSummary
import kz.aiu.dariq.ui.rememberUiFormats
import java.time.LocalDate

/**
 * Intake history from Room: expected intakes joined with recorded marks by the domain layer.
 * The day and status filters survive rotation and tab switches; future intakes are shown as
 * planned and cannot be marked.
 */
@Composable
fun HistoryScreen(history: List<HistoryItem>, week: PeriodSummary?, weekOffset: Int, onWeek: (Int) -> Unit,
    onMark: (HistoryItem, DoseStatus) -> Unit, onOpenSchedule: () -> Unit, modifier: Modifier = Modifier) {
    val formats = rememberUiFormats()
    val today = LocalDate.now(formats.zone)
    var dayEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    var filterName by rememberSaveable { mutableStateOf(HistoryFilter.ALL.name) }
    val day = dayEpoch?.let { LocalDate.ofEpochDay(it) }
    val filter = HistoryFilter.valueOf(filterName)
    val visible = remember(history, day, filter) { HistoryUi.filter(history, day, filter, formats.zone) }
    val grouped = remember(visible) { HistoryUi.byDay(visible, formats.zone) }

    LazyColumn(modifier.fillMaxSize().testTag("history-screen"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "title") { ScreenTitle(stringResource(R.string.hist_title), Modifier.contentWidth(), stringResource(R.string.hist_subtitle)) }
        item(key = "week") { WeeklyStatsCard(week, weekOffset, formats, onWeek, Modifier.contentWidth()) }
        if (history.isEmpty()) {
            item(key = "empty") {
                EmptyState(stringResource(R.string.hist_empty_title), stringResource(R.string.hist_empty_message),
                    Modifier.contentWidth().testTag("history-empty"), Glyph.Calendar,
                    stringResource(R.string.hist_open_schedule), onOpenSchedule)
            }
            return@LazyColumn
        }
        item(key = "days") {
            DayPicker(day, today, formats) { picked -> dayEpoch = picked?.toEpochDay() }
        }
        item(key = "filters") { StatusFilters(filter) { filterName = it.name } }
        day?.let { picked ->
            item(key = "summary") { DaySummaryCard(history, picked, formats) }
        }
        if (visible.isEmpty()) item(key = "no-match") {
            Text(stringResource(R.string.hist_empty_filter), Modifier.contentWidth().padding(vertical = 24.dp),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        grouped.forEach { (date, items) ->
            item(key = "h$date") {
                Text(formats.weekdayDate(date), Modifier.contentWidth().padding(top = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary)
            }
            items(items, key = { it.entry.scheduleId + "@" + it.entry.scheduledAt.toEpochMilli() }) { item ->
                DoseHistoryCard(item, formats, onMark, Modifier.contentWidth().animateItem())
            }
        }
    }
}

@Composable
private fun DayPicker(selected: LocalDate?, today: LocalDate, formats: kz.aiu.dariq.ui.UiFormats, onPick: (LocalDate?) -> Unit) {
    LazyRow(Modifier.fillMaxWidth().testTag("history-days"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(selected == null, onClick = { onPick(null) }, label = { Text(stringResource(R.string.hist_all_days)) })
        }
        items(HistoryUi.pickableDays(today), key = { it.toEpochDay() }) { date ->
            FilterChip(selected == date, onClick = { onPick(if (selected == date) null else date) },
                label = { Text(formats.dayMonth(date)) },
                leadingIcon = if (selected == date) { { DariqGlyph(Glyph.Check, size = 16.dp) } } else null)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusFilters(current: HistoryFilter, onPick: (HistoryFilter) -> Unit) {
    FlowRow(Modifier.contentWidth().testTag("history-filters"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HistoryFilter.entries.forEach { filter ->
            val label = stringResource(when (filter) {
                HistoryFilter.ALL -> R.string.hist_filter_all
                HistoryFilter.TAKEN -> R.string.hist_filter_taken
                HistoryFilter.SKIPPED -> R.string.hist_filter_skipped
                HistoryFilter.OPEN -> R.string.hist_filter_open
                HistoryFilter.PLANNED -> R.string.hist_filter_planned
            })
            FilterChip(current == filter, onClick = { onPick(filter) }, label = { Text(label) },
                leadingIcon = if (current == filter) { { DariqGlyph(Glyph.Check, size = 16.dp) } } else null)
        }
    }
}

@Composable
private fun DaySummaryCard(history: List<HistoryItem>, day: LocalDate, formats: kz.aiu.dariq.ui.UiFormats) {
    val summary = remember(history, day) { HistoryUi.daySummary(history, day, formats.zone) }
    Surface(Modifier.contentWidth().testTag("day-summary"), shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.hist_day_summary, formats.weekdayDate(day)), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(listOf(stringResource(R.string.hist_count_taken, summary.taken),
                stringResource(R.string.hist_count_skipped, summary.skipped),
                stringResource(R.string.hist_count_missed, summary.missed),
                stringResource(R.string.hist_count_unmarked, summary.unmarked),
                stringResource(R.string.hist_count_planned, summary.upcoming)).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
