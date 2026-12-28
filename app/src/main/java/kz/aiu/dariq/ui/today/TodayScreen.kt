package kz.aiu.dariq.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kz.aiu.dariq.HistoryItem
import kz.aiu.dariq.NextDose
import kz.aiu.dariq.R
import kz.aiu.dariq.design.*
import kz.aiu.dariq.domain.DoseState
import kz.aiu.dariq.domain.DoseStatus
import kz.aiu.dariq.ui.UiFormats
import kz.aiu.dariq.ui.history.doseLook
import kz.aiu.dariq.ui.rememberUiFormats
import kz.aiu.dariq.ui.theme.DariqTheme
import java.time.Instant

/**
 * The signed-in home: what to take next, today's intakes and what was actually marked.
 * It records only what the user taps and never suggests changing or making up a dose.
 */
@Composable
fun TodayScreen(
    history: List<HistoryItem>, nextDose: NextDose?, onMark: (HistoryItem, DoseStatus) -> Unit,
    onHistory: () -> Unit, onLibrary: () -> Unit, onSchedule: () -> Unit, onFind: () -> Unit,
    modifier: Modifier = Modifier, clock: () -> Instant = Instant::now,
) {
    val formats = rememberUiFormats()
    val now by produceState(clock()) { while (true) { delay(15_000); value = clock() } }
    val plan = remember(history, now) { TodayUi.plan(history, now, formats.zone) }
    LazyColumn(modifier.fillMaxSize().testTag("today"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "title") {
            ScreenTitle(stringResource(R.string.today_title), Modifier.contentWidth(),
                formats.weekdayDate(now.atZone(formats.zone).toLocalDate()))
        }
        item(key = "next") { NextCard(plan, nextDose, now, formats, onMark, onFind, Modifier.contentWidth()) }
        if (plan.items.isNotEmpty()) {
            item(key = "stats") {
                Row(Modifier.contentWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(plan.taken, stringResource(R.string.today_taken), Modifier.weight(1f))
                    Stat(plan.skipped, stringResource(R.string.today_skipped), Modifier.weight(1f))
                    if (plan.open > 0) Stat(plan.open, stringResource(R.string.today_open), Modifier.weight(1f))
                    Stat(plan.upcoming, stringResource(R.string.today_upcoming), Modifier.weight(1f))
                }
            }
            item(key = "plan") { SectionHeader(stringResource(R.string.today_plan), Modifier.contentWidth()) }
            items(plan.items, key = { it.entry.scheduleId + it.entry.scheduledAt }) { item ->
                IntakeRow(item, formats, onMark, Modifier.contentWidth().animateItem())
            }
        }
        item(key = "links") {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(Modifier.contentWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryActionButton(stringResource(R.string.today_history), onHistory, Modifier.testTag("today-history"), glyph = Glyph.Clock)
                SecondaryActionButton(stringResource(R.string.today_library), onLibrary, glyph = Glyph.Pill)
                SecondaryActionButton(stringResource(R.string.today_all_schedules), onSchedule, glyph = Glyph.Calendar)
            }
        }
    }
}

@Composable
private fun NextCard(plan: TodayPlan, nextDose: NextDose?, now: Instant, formats: UiFormats,
    onMark: (HistoryItem, DoseStatus) -> Unit, onFind: () -> Unit, modifier: Modifier) {
    val colors = DariqTheme.colors
    Column(modifier.heroBackground().padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val focus = plan.focus
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                when {
                    focus != null -> {
                        val due = focus.entry.state == DoseState.DUE
                        val (hours, minutes) = TodayUi.remaining(focus.entry.scheduledAt, now)
                        val wait = if (hours > 0) stringResource(R.string.today_in_hours, hours, minutes)
                            else stringResource(R.string.today_in_minutes, minutes)
                        Text(if (due) stringResource(R.string.today_due) else stringResource(R.string.today_next) + " · " + wait,
                            color = colors.onHeroMuted, style = MaterialTheme.typography.labelLarge)
                        Text(formats.time(focus.entry.scheduledAt), color = colors.onHero,
                            style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    }
                    plan.items.isNotEmpty() -> Text(stringResource(R.string.today_no_more), color = colors.onHero,
                        style = MaterialTheme.typography.titleLarge)
                    else -> Text(stringResource(R.string.today_empty_title), color = colors.onHero,
                        style = MaterialTheme.typography.titleLarge)
                }
            }
            if (plan.items.isNotEmpty()) ProgressRing(plan.taken, plan.items.size)
        }
        if (focus != null) {
            Text(focus.medicineName, color = colors.onHero, style = MaterialTheme.typography.titleLarge, maxLines = 3,
                overflow = TextOverflow.Ellipsis)
            if (focus.dosage.isNotBlank()) Text(focus.dosage, color = colors.onHeroMuted)
            if (focus.entry.state == DoseState.DUE) MarkButtons(focus, formats, onMark, onHero = true)
        } else if (nextDose != null) {
            // Nothing left today: say when the next one is, which may be another day.
            Text(stringResource(R.string.today_later, formats.dateTime(nextDose.occurrence.at)), color = colors.onHeroMuted)
            Text(nextDose.medicineName, color = colors.onHero, style = MaterialTheme.typography.titleMedium)
        } else if (plan.items.isEmpty()) {
            Text(stringResource(R.string.today_empty_text), color = colors.onHeroMuted)
            Button(onClick = onFind, modifier = Modifier.padding(top = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0B4F86))) {
                Text(stringResource(R.string.today_add))
            }
        }
    }
}

@Composable
private fun ProgressRing(taken: Int, total: Int) {
    val motion = motionEnabled()
    val sweep by animateFloatAsState(360f * taken / total,
        tween(if (motion) 500 else 0, easing = FastOutSlowInEasing), label = "taken share")
    val description = stringResource(R.string.today_progress_desc, taken, total)
    val accent = Color(0xFFA7F3D0)
    Box(Modifier.size(78.dp).semantics(mergeDescendants = true) { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val width = 7.dp.toPx()
            drawArc(Color.White.copy(alpha = .22f), 0f, 360f, false, style = Stroke(width))
            if (sweep > 0f) drawArc(accent, -90f, sweep, false, style = Stroke(width, cap = StrokeCap.Round))
        }
        Text(stringResource(R.string.today_progress, taken, total), Modifier.clearAndSetSemantics { },
            color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Stat(value: Int, label: String, modifier: Modifier) {
    Surface(modifier.fillMaxHeight(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(vertical = 10.dp, horizontal = 4.dp).semantics(mergeDescendants = true) { },
            horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(value, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "count") {
                Text(it.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2)
        }
    }
}

@Composable
private fun MarkButtons(item: HistoryItem, formats: UiFormats, onMark: (HistoryItem, DoseStatus) -> Unit, onHero: Boolean) {
    val time = formats.time(item.entry.scheduledAt)
    val taken = stringResource(R.string.hist_mark_taken_desc, item.medicineName, time)
    val skipped = stringResource(R.string.hist_mark_skipped_desc, item.medicineName, time)
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onMark(item, DoseStatus.TAKEN) }, modifier = Modifier.semantics { contentDescription = taken },
            colors = if (onHero) ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0B4F86))
                else ButtonDefaults.buttonColors()) {
            DariqGlyph(Glyph.Check, size = 16.dp); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.hist_mark_taken))
        }
        OutlinedButton(onClick = { onMark(item, DoseStatus.SKIPPED) }, modifier = Modifier.semantics { contentDescription = skipped },
            colors = if (onHero) ButtonDefaults.outlinedButtonColors(contentColor = Color.White) else ButtonDefaults.outlinedButtonColors()) {
            Text(stringResource(R.string.hist_mark_skipped))
        }
    }
}

@Composable
private fun IntakeRow(item: HistoryItem, formats: UiFormats, onMark: (HistoryItem, DoseStatus) -> Unit, modifier: Modifier) {
    val look = doseLook(item.entry.state)
    val motion = motionEnabled()
    Surface(modifier.testTag("today-row"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(formats.time(item.entry.scheduledAt), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(item.medicineName, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (item.dosage.isNotBlank()) Text(item.dosage, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // A new mark pops in, so the change is seen and not only counted.
                    AnimatedContent(look, transitionSpec = {
                        if (motion) (scaleIn(spring(Spring.DampingRatioMediumBouncy), .7f) + fadeIn()) togetherWith fadeOut()
                        else fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                    }, label = "intake state") { shown ->
                        Row(Modifier.padding(top = 4.dp).background(shown.container, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DariqGlyph(shown.glyph, Modifier.clearAndSetSemantics { }, tint = shown.content, size = 14.dp)
                            Text(shown.label, color = shown.content, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            if (item.entry.state == DoseState.UNMARKED) MarkButtons(item, formats, onMark, onHero = false)
        }
    }
}
