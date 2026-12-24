package kz.aiu.dariq.ui.medicine

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.design.*
import kz.aiu.dariq.tr

/**
 * Everything OpenFDA returned for one label. Missing fields are named and explained, never
 * filled in. Saving and scheduling require an account; [signedIn] only changes the hint.
 */
@Composable
fun MedicineDetailsScreen(
    medicine: Medicine, saved: Boolean, scheduleCount: Int, signedIn: Boolean,
    onBack: () -> Unit, onSave: (Boolean) -> Unit, onAddSchedule: () -> Unit, onOpenSchedules: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val sourceNotice = tr("Источник: OpenFDA, США. Данные справочные и могут отличаться от инструкций в Казахстане. Следуйте назначению специалиста.")
    val sections = listOf(
        stringResource(R.string.med_brand) to medicine.name,
        tr("Название вещества") to medicine.generic,
        tr("Производитель") to medicine.manufacturer,
        tr("Действующие вещества") to medicine.ingredients,
        tr("Показания") to medicine.indications,
        tr("Предупреждения") to medicine.warnings,
        tr("Противопоказания") to medicine.contraindications,
    )
    Column(modifier.fillMaxSize()) {
        DariqTopBar(stringResource(R.string.med_details_title), onBack, Modifier.padding(horizontal = 4.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medicine.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold)
                    if (medicine.generic.isNotBlank()) Text(medicine.generic, style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (saved || scheduleCount > 0) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (saved) Badge(Glyph.BookmarkFilled, stringResource(R.string.med_saved_badge))
                        if (scheduleCount > 0) Badge(Glyph.Clock, stringResource(R.string.med_schedules_count, scheduleCount))
                    }
                }
            }
            item {
                Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!signedIn) NoticeBanner(stringResource(R.string.med_sign_in_hint), glyph = Glyph.Lock)
                    PrimaryActionButton(stringResource(R.string.med_add_schedule), onAddSchedule,
                        Modifier.fillMaxWidth().testTag("add-schedule"), glyph = Glyph.Plus)
                    // The label flips only after Room reports the change, so it never claims an unsaved state.
                    AnimatedContent(saved, transitionSpec = { (fadeIn() + scaleIn(initialScale = .92f)) togetherWith fadeOut() },
                        label = "library state", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { inLibrary ->
                        SecondaryActionButton(
                            stringResource(if (inLibrary) R.string.med_remove_library else R.string.med_save_library),
                            onClick = { if (inLibrary && signedIn) confirmRemove = true else onSave(!inLibrary) },
                            modifier = Modifier.fillMaxWidth().testTag("library-toggle"),
                            glyph = if (inLibrary) Glyph.BookmarkFilled else Glyph.Bookmark)
                    }
                    if (scheduleCount > 0) TextButton(onClick = onOpenSchedules) {
                        Text(stringResource(R.string.med_open_schedule_count, scheduleCount))
                    }
                }
            }
            item {
                NoticeBanner(sourceNotice, Modifier.contentWidth(), Glyph.Info, StateTone.Warning)
            }
            item { SectionHeader(stringResource(R.string.med_label_section), Modifier.contentWidth()) }
            sections.forEachIndexed { index, (title, value) ->
                item(key = "section-$index") { LabelSection(title, value, Modifier.contentWidth()) }
            }
        }
    }
    if (confirmRemove) {
        ConfirmationDialog(
            title = stringResource(R.string.med_remove_title),
            text = if (scheduleCount > 0) stringResource(R.string.med_remove_text_schedules, scheduleCount)
                else stringResource(R.string.med_remove_text_plain),
            confirmLabel = tr("Убрать"),
            onConfirm = { confirmRemove = false; onSave(false) },
            onDismiss = { confirmRemove = false })
    }
}

/** One label field; long text starts collapsed and can be expanded. Text is selectable for copying. */
@Composable
private fun LabelSection(title: String, value: String, modifier: Modifier = Modifier) {
    val long = value.length > MedicineUi.COLLAPSE_AFTER
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            if (value.isBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DariqGlyph(Glyph.Info, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 16.dp)
                    Text(tr("Нет данных в источнике") + ". " + stringResource(R.string.med_field_missing),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                SelectionContainer {
                    Text(if (long && !expanded) value.take(MedicineUi.COLLAPSE_AFTER).trimEnd() + "…" else value,
                        style = MaterialTheme.typography.bodyLarge)
                }
                if (long) TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(stringResource(if (expanded) R.string.med_show_less else R.string.med_show_more))
                }
            }
        }
    }
}
