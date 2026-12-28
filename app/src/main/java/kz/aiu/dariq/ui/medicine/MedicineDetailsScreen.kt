package kz.aiu.dariq.ui.medicine

import java.time.Instant
import kz.aiu.dariq.ui.theme.DariqTheme
import kz.aiu.dariq.ui.rememberUiFormats
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.MedicineSource
import kz.aiu.dariq.data.catalog.NddaCatalog
import kz.aiu.dariq.design.*
import kz.aiu.dariq.tr

/**
 * Everything the selected source returned for one record. Missing fields are named and explained, never
 * filled in. Saving and scheduling require an account; [signedIn] only changes the hint.
 */
@Composable
fun MedicineDetailsScreen(
    medicine: Medicine, saved: Boolean, scheduleCount: Int, signedIn: Boolean,
    onBack: () -> Unit, onSave: (Boolean) -> Unit, onAddSchedule: () -> Unit, onOpenSchedules: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val isKazakhstan = medicine.source == MedicineSource.KAZAKHSTAN_REGISTER
    val links = LocalUriHandler.current
    val sourceNotice = stringResource(if (isKazakhstan) R.string.kz_details_notice else R.string.med_source_notice)
    val sections = listOf(
        tr("Действующие вещества") to medicine.ingredients,
        tr("Показания") to medicine.indications,
        tr("Предупреждения") to medicine.warnings,
        tr("Противопоказания") to medicine.contraindications,
    )
    val listState = rememberLazyListState()
    // Once the name has scrolled away, the bar carries it, so it is never half hidden.
    val titleGone by remember { derivedStateOf { listState.firstVisibleItemIndex > 1 } }
    Column(modifier.fillMaxSize()) {
        DariqTopBar(if (titleGone) medicine.name else stringResource(R.string.med_details_title), onBack,
            Modifier.padding(horizontal = 4.dp)) {
            HeartButton(saved, medicine.name, { if (saved) confirmRemove = true else onSave(true) })
        }
        LazyColumn(Modifier.fillMaxSize(), listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(Modifier.contentWidth().medicineShared(medicine.id).heroBackground().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    MedicineArt(Modifier.fillMaxWidth().height(130.dp))
                    Text(stringResource(R.string.med_art_caption), color = DariqTheme.colors.onHero,
                        style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                }
            }
            item {
                Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medicine.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    if (medicine.generic.isNotBlank()) Text(stringResource(R.string.med_substance_line, medicine.generic),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(sourceLine(medicine), style = MaterialTheme.typography.labelMedium, color = DariqTheme.colors.info)
                    if (scheduleCount > 0) Badge(Glyph.Clock, stringResource(R.string.med_schedules_count, scheduleCount), Modifier.padding(top = 4.dp))
                }
            }
            item { FactsCard(medicine, Modifier.contentWidth()) }
            if (isKazakhstan) item {
                TextButton(onClick = { runCatching { links.openUri(NddaCatalog.officialUrl) } }, modifier = Modifier.contentWidth()) {
                    Text(stringResource(R.string.kz_open))
                }
            }
            item {
                Column(Modifier.contentWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryActionButton(stringResource(R.string.med_add_schedule), onAddSchedule,
                        Modifier.fillMaxWidth().testTag("add-schedule"), glyph = Glyph.Plus)
                    // The label flips only after Room reports the change, so it never claims an unsaved state.
                    AnimatedContent(saved, transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "library state", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { inLibrary ->
                        SecondaryActionButton(
                            stringResource(if (inLibrary) R.string.med_remove_library else R.string.med_save_library),
                            onClick = { if (inLibrary) confirmRemove = true else onSave(true) },
                            modifier = Modifier.fillMaxWidth().testTag("library-toggle"),
                            glyph = if (inLibrary) Glyph.HeartFilled else Glyph.Heart)
                    }
                    if (!signedIn) NoticeBanner(stringResource(R.string.fav_guest_hint), glyph = Glyph.Info)
                    if (scheduleCount > 0) TextButton(onClick = onOpenSchedules) {
                        Text(stringResource(R.string.med_open_schedule_count, scheduleCount))
                    }
                }
            }
            item { NoticeBanner(sourceNotice, Modifier.contentWidth(), Glyph.Alert, StateTone.Warning) }
            if (!isKazakhstan) {
                item { SectionHeader(stringResource(R.string.med_label_section), Modifier.contentWidth()) }
                sections.forEachIndexed { index, (title, value) ->
                    item(key = "section-$index") { LabelSection(title, value, Modifier.contentWidth()) }
                }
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

/** The structured fields, each with its value or an honest "not given". */
@Composable
private fun FactsCard(medicine: Medicine, modifier: Modifier) {
    val formats = rememberUiFormats()
    val facts = buildList {
        add(stringResource(R.string.filter_substance) to medicine.generic)
        add(stringResource(if (medicine.source == MedicineSource.KAZAKHSTAN_REGISTER) R.string.med_fact_form else R.string.filter_route) to
            if (medicine.source == MedicineSource.KAZAKHSTAN_REGISTER) medicine.form else medicine.route.lowercase().replaceFirstChar(Char::uppercase))
        add(stringResource(R.string.filter_maker) to medicine.manufacturer)
        if (medicine.source == MedicineSource.KAZAKHSTAN_REGISTER) {
            add(stringResource(R.string.med_fact_registration_number) to medicine.registrationNumber)
            add(stringResource(R.string.med_fact_country) to medicine.country)
            add(stringResource(R.string.med_fact_registration_status) to medicine.registrationStatus)
            add(stringResource(R.string.med_fact_registration_expiry) to registerDate(medicine.registrationExpiryDate)?.let(formats::date).orEmpty())
        }
        add(stringResource(R.string.med_fact_source) to stringResource(if (medicine.source == MedicineSource.KAZAKHSTAN_REGISTER)
            R.string.source_kz else R.string.source_openfda))
        add(stringResource(if (medicine.source == MedicineSource.KAZAKHSTAN_REGISTER) R.string.med_fact_registration_date else R.string.med_fact_label_date) to
            labelDate(medicine)?.let(formats::date).orEmpty())
        add(stringResource(R.string.med_fact_fetched) to if (medicine.fetchedAt > 0)
            formats.date(Instant.ofEpochMilli(medicine.fetchedAt).atZone(formats.zone).toLocalDate()) else "")
    }
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            facts.forEachIndexed { index, (label, value) ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Label above value: long manufacturers and large fonts never collide.
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) { }) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value.ifBlank { stringResource(R.string.med_not_given) }, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun registerDate(value: String) =
    runCatching { java.time.LocalDate.parse(value, java.time.format.DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()

/** One label field; long text starts collapsed and can be expanded. Text is selectable for copying. */
@Composable
private fun LabelSection(title: String, value: String, modifier: Modifier = Modifier) {
    val long = value.length > MedicineUi.COLLAPSE_AFTER
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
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
