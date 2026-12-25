package kz.aiu.dariq.ui.history

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.design.DariqGlyph
import kz.aiu.dariq.design.Glyph
import kz.aiu.dariq.design.motionEnabled
import kz.aiu.dariq.domain.DaySummary
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.PeriodSummary
import kz.aiu.dariq.ui.UiFormats
import java.time.LocalDate
import java.time.format.TextStyle

/**
 * Weekly statistics from [PeriodSummary]. Bars stack taken, skipped/missed, not marked and
 * upcoming intakes; every day has a text description for TalkBack and the totals are written
 * out under the chart. The percentage comes from the domain summary and only counts intakes
 * whose time has passed; with none due, it is replaced by an explanation.
 */
@Composable
fun WeeklyStatsCard(summary: PeriodSummary?, offset: Int, formats: UiFormats, onWeek: (Int) -> Unit, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth().testTag("weekly-stats"), shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.stats_title), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    val days = summary?.days
                    if (!days.isNullOrEmpty()) Text(
                        (if (offset == 0) stringResource(R.string.stats_current) + " · " else "") +
                            stringResource(R.string.stats_period, formats.dayMonth(days.first().date), formats.dayMonth(days.last().date)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val prev = stringResource(R.string.stats_prev)
                val next = stringResource(R.string.stats_next)
                IconButton(onClick = { onWeek(offset - 1) }, modifier = Modifier.semantics { contentDescription = prev }) {
                    DariqGlyph(Glyph.ChevronLeft)
                }
                IconButton(onClick = { onWeek(offset + 1) }, enabled = offset < 0, modifier = Modifier.semantics { contentDescription = next }) {
                    DariqGlyph(Glyph.ChevronRight)
                }
            }
            if (summary == null) return@Column
            if (HistoryUi.isEmpty(summary)) {
                Text(stringResource(R.string.stats_empty), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            WeeklyChart(summary, formats)
            Legend()
            Text(countsLine(summary.taken, summary.skipped, summary.missed, summary.unmarked, summary.days.sumOf { it.upcoming }),
                style = MaterialTheme.typography.bodyMedium)
            Text(summary.adherencePercent?.let { stringResource(R.string.stats_adherence, it) } ?: stringResource(R.string.stats_no_due),
                style = MaterialTheme.typography.bodyMedium, fontWeight = if (summary.adherencePercent != null) FontWeight.SemiBold else null,
                color = if (summary.adherencePercent != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class Segment(val count: Int, val color: Color, val dashed: Boolean = false)

@Composable
private fun WeeklyChart(summary: PeriodSummary, formats: UiFormats) {
    val c = MaterialTheme.colorScheme
    val max = summary.days.maxOf { it.planned }.coerceAtLeast(1)
    // One animation for the whole chart, not one per bar.
    val progress = remember(summary) { Animatable(0f) }
    val motion = motionEnabled()
    LaunchedEffect(summary, motion) { if (motion) progress.animateTo(1f, tween(500)) else progress.snapTo(1f) }
    val chartDescription = stringResource(R.string.stats_chart_desc)
    Row(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = chartDescription },
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        summary.days.forEach { day ->
            val segments = listOf(Segment(day.taken, c.secondary), Segment(day.skipped + day.missed, c.tertiary),
                Segment(day.unmarked, c.outline), Segment(day.upcoming, c.primary, dashed = true))
            val description = dayDescription(day, formats)
            Column(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Text(day.planned.toString(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Canvas(Modifier.width(22.dp).weight(1f).padding(vertical = 4.dp)) {
                    val unit = size.height / max * progress.value
                    var bottom = size.height
                    val radius = CornerRadius(6.dp.toPx())
                    if (day.planned == 0) drawRoundRect(c.surfaceVariant, Offset(0f, size.height - 4.dp.toPx()),
                        Size(size.width, 4.dp.toPx()), radius)
                    segments.forEach { segment ->
                        if (segment.count == 0) return@forEach
                        val h = segment.count * unit
                        val top = bottom - h
                        if (segment.dashed) drawRoundRect(segment.color, Offset(1f, top + 1f), Size(size.width - 2f, h - 2f), radius,
                            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
                        else drawRoundRect(segment.color, Offset(0f, top), Size(size.width, h), radius)
                        bottom = top - 2.dp.toPx()
                    }
                }
                val today = day.date == LocalDate.now(formats.zone)
                Text(day.date.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, formats.locale),
                    style = MaterialTheme.typography.labelSmall, fontWeight = if (today) FontWeight.Bold else null,
                    color = if (today) c.primary else c.onSurfaceVariant)
            }
        }
    }
}

/** Totals as text. Taken is always shown; other states only when they occurred, so the line stays short. */
@Composable
internal fun countsLine(taken: Int, skipped: Int, missed: Int, unmarked: Int, upcoming: Int): String =
    listOf(R.string.hist_count_taken to taken, R.string.hist_count_skipped to skipped, R.string.hist_count_missed to missed,
        R.string.hist_count_unmarked to unmarked, R.string.hist_count_planned to upcoming)
        .filterIndexed { index, (_, count) -> index == 0 || count > 0 }
        .map { (id, count) -> stringResource(id, count) }
        .joinToString(" · ")

@Composable
private fun dayDescription(day: DaySummary, formats: UiFormats): String = stringResource(R.string.stats_day_desc,
    formats.weekdayDate(day.date), day.planned, day.taken, day.skipped + day.missed, day.unmarked, day.upcoming)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    val c = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clearAndSetSemantics { }) {
        LegendItem(Glyph.Check, c.secondary, doseLook(DoseState.TAKEN).label)
        LegendItem(Glyph.Close, c.tertiary, doseLook(DoseState.SKIPPED).label)
        LegendItem(Glyph.Info, c.outline, doseLook(DoseState.UNMARKED).label)
        LegendItem(Glyph.Calendar, c.primary, stringResource(R.string.stats_legend_upcoming))
    }
}

@Composable
private fun LegendItem(glyph: Glyph, color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DariqGlyph(glyph, tint = color, size = 14.dp)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
