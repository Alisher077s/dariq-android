package kz.aiu.dariq.ui.schedule

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kz.aiu.dariq.EditorState
import kz.aiu.dariq.R
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.ScheduleInput
import kz.aiu.dariq.design.*
import kz.aiu.dariq.domain.ScheduleValidation
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/**
 * Full-screen editor for a new or existing schedule. The draft lives in [ScheduleForm] and
 * survives rotation; it is only cleared after the ViewModel reports a saved id, so a failed
 * save keeps everything the user typed. The dosage is free text from the prescription.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditor(medicine: Medicine, existing: Schedule?, editor: EditorState,
    onDismiss: () -> Unit, onSave: (List<ScheduleInput>) -> Unit) {
    val initial = remember(existing?.id) {
        existing?.let(ScheduleForm::from) ?: ScheduleForm.new(LocalDate.now(), ZoneId.systemDefault().id)
    }
    var form by rememberSaveable(existing?.id, stateSaver = ScheduleForm.Saver) { mutableStateOf(initial) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf<Int?>(null) }
    var pickingStart by rememberSaveable { mutableStateOf(false) }
    var pickingEnd by rememberSaveable { mutableStateOf(false) }
    val local = form.problems()
    val problems = if (attempted) local + ScheduleForm.fieldsFor(editor.errors) else ScheduleForm.fieldsFor(editor.errors)
    val dirty = form != initial
    fun close() { if (dirty && !editor.saving) confirmDiscard = true else onDismiss() }
    fun save() {
        attempted = true
        if (local.isEmpty() && !editor.saving) onSave(form.toInputs())
    }
    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }

    Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                EditorTopBar(stringResource(if (existing == null) R.string.sched_new_title else R.string.sched_edit_title),
                    saving = editor.saving, onClose = ::close, onSave = ::save)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                    .contentWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    MedicineHeader(medicine)
                    AnimatedVisibility(editor.failed || (attempted && problems.isNotEmpty()),
                        enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        NoticeBanner(stringResource(if (editor.failed) R.string.sched_save_failed else R.string.sched_fix_errors),
                            glyph = Glyph.Alert, tone = StateTone.Error)
                    }
                    DosageField(form.dosage, problems[FormField.DOSAGE]) { form = form.copy(dosage = it) }
                    TimesField(form, problems[FormField.TIMES], timeFormat,
                        onEdit = { pickingTime = it },
                        onAdd = { form = form.addTime(form.suggestNextTime()) },
                        onRemove = { form = form.removeTime(it) })
                    WeekdaysField(form.weekdays, problems[FormField.WEEKDAYS], locale,
                        onToggle = { form = form.toggleDay(it) }, onSet = { form = form.copy(weekdays = it) })
                    PeriodField(form, problems[FormField.END_DATE], dateFormat,
                        onStart = { pickingStart = true }, onEnd = { pickingEnd = true },
                        onIndefinite = { indefinite ->
                            form = form.copy(endDate = if (indefinite) null else maxOf(form.startDate, LocalDate.now()).plusDays(29))
                        })
                    if (existing != null) SwitchRow(stringResource(R.string.sched_enabled), stringResource(R.string.sched_enabled_help),
                        form.enabled) { form = form.copy(enabled = it) }
                    Text(stringResource(R.string.sched_timezone, form.zoneId), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PrimaryActionButton(stringResource(R.string.sched_save), ::save, Modifier.fillMaxWidth().testTag("schedule-save"),
                        loading = editor.saving, loadingLabel = stringResource(R.string.design_saving), glyph = Glyph.Check)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    pickingTime?.let { index ->
        val current = form.times.getOrNull(index) ?: LocalTime.of(9, 0)
        TimeDialog(current, onDismiss = { pickingTime = null }) { picked ->
            form = form.withTime(index, picked); pickingTime = null
        }
    }
    if (pickingStart) DateDialog(form.startDate, minDate = null, onDismiss = { pickingStart = false }) {
        form = form.copy(startDate = it); pickingStart = false
    }
    if (pickingEnd) DateDialog(form.endDate ?: form.startDate, minDate = form.startDate, onDismiss = { pickingEnd = false }) {
        form = form.copy(endDate = it); pickingEnd = false
    }
    if (confirmDiscard) ConfirmationDialog(stringResource(R.string.sched_discard_title), stringResource(R.string.sched_discard_text),
        stringResource(R.string.sched_discard), onConfirm = { confirmDiscard = false; onDismiss() },
        onDismiss = { confirmDiscard = false }, dismissLabel = stringResource(R.string.sched_keep_editing))
}

@Composable
private fun EditorTopBar(title: String, saving: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    val closeLabel = stringResource(R.string.sched_close)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = closeLabel }) {
            DariqGlyph(Glyph.Close, size = 22.dp)
        }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onSave, enabled = !saving) { Text(stringResource(R.string.sched_save), fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun MedicineHeader(medicine: Medicine) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            DariqGlyph(Glyph.Pill, Modifier.padding(10.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 22.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(medicine.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (medicine.generic.isNotBlank()) Text(medicine.generic, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun problemText(problem: FormProblem?): String? = when (problem) {
    null -> null
    FormProblem.REQUIRED -> stringResource(R.string.sched_err_dosage_empty)
    FormProblem.TOO_LONG -> pluralStringResource(R.plurals.sched_err_dosage_long, ScheduleValidation.MAX_DOSAGE, ScheduleValidation.MAX_DOSAGE)
    FormProblem.DUPLICATE_TIME -> stringResource(R.string.sched_err_time_duplicate)
    FormProblem.NO_TIME -> stringResource(R.string.sched_err_time_invalid)
    FormProblem.NO_WEEKDAYS -> stringResource(R.string.sched_err_weekdays)
    FormProblem.END_BEFORE_START -> stringResource(R.string.sched_err_end_before)
}

@Composable
private fun FieldError(text: String?) {
    AnimatedVisibility(text != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            DariqGlyph(Glyph.Alert, tint = MaterialTheme.colorScheme.error, size = 16.dp)
            Text(text.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DosageField(value: String, problem: FormProblem?, change: (String) -> Unit) {
    val error = problemText(problem)
    OutlinedTextField(value, { change(it.take(ScheduleValidation.MAX_DOSAGE + 20)) },
        Modifier.fillMaxWidth().testTag("dosage").then(if (error != null) Modifier.semantics { error(error) } else Modifier),
        label = { Text(stringResource(R.string.sched_dosage_label)) },
        placeholder = { Text(stringResource(R.string.sched_dosage_hint)) },
        supportingText = { Text(error ?: stringResource(R.string.sched_dosage_help)) },
        isError = error != null, minLines = 2, maxLines = 4,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimesField(form: ScheduleForm, problem: FormProblem?, format: DateTimeFormatter,
    onEdit: (Int) -> Unit, onAdd: () -> Unit, onRemove: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(stringResource(R.string.sched_times),
            subtitle = if (!form.editing) stringResource(R.string.sched_times_help) else null)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            form.times.forEachIndexed { index, time ->
                val text = time.format(format)
                val change = stringResource(R.string.sched_change_time, text)
                val remove = stringResource(R.string.sched_remove_time, text)
                InputChip(selected = false, onClick = { onEdit(index) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = change },
                    label = { Text(text, style = MaterialTheme.typography.titleMedium) },
                    leadingIcon = { DariqGlyph(Glyph.Clock, size = 18.dp) },
                    trailingIcon = if (!form.editing && form.times.size > 1) {
                        { DariqGlyph(Glyph.Close, Modifier.clickable(onClickLabel = remove) { onRemove(index) }
                            .semantics { contentDescription = remove }, size = 18.dp) }
                    } else null)
            }
            if (!form.editing) AssistChip(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp),
                label = { Text(stringResource(R.string.sched_add_time)) }, leadingIcon = { DariqGlyph(Glyph.Plus, size = 18.dp) })
        }
        FieldError(problemText(problem))
        if (!form.editing && form.times.size > 1) Text(stringResource(R.string.sched_summary_multi, form.times.distinct().size),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekdaysField(days: Set<DayOfWeek>, problem: FormProblem?, locale: java.util.Locale,
    onToggle: (DayOfWeek) -> Unit, onSet: (Set<DayOfWeek>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(stringResource(R.string.sched_weekdays))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.forEach { day ->
                val full = day.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                FilterChip(selected = day in days, onClick = { onToggle(day) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = full },
                    label = { Text(day.getDisplayName(TextStyle.SHORT_STANDALONE, locale)) },
                    leadingIcon = if (day in days) { { DariqGlyph(Glyph.Check, size = 16.dp) } } else null)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { onSet(DayOfWeek.entries.toSet()) }) { Text(stringResource(R.string.sched_every_day)) }
            TextButton(onClick = { onSet(DayOfWeek.entries.filter { it.value <= 5 }.toSet()) }) {
                Text(stringResource(R.string.sched_workdays))
            }
        }
        FieldError(problemText(problem))
    }
}

@Composable
private fun PeriodField(form: ScheduleForm, problem: FormProblem?, format: DateTimeFormatter,
    onStart: () -> Unit, onEnd: () -> Unit, onIndefinite: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(stringResource(R.string.sched_period))
        DateButton(stringResource(R.string.sched_start), form.startDate.format(format), onStart)
        SwitchRow(stringResource(R.string.sched_no_end), stringResource(R.string.sched_no_end_help), form.indefinite, onIndefinite)
        AnimatedVisibility(!form.indefinite, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            DateButton(stringResource(R.string.sched_end), form.endDate?.format(format).orEmpty(), onEnd, problem != null)
        }
        FieldError(problemText(problem))
    }
}

@Composable
private fun DateButton(label: String, value: String, onClick: () -> Unit, error: Boolean = false) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp,
            if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { role = Role.Button }) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DariqGlyph(Glyph.Calendar, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge)
            }
            DariqGlyph(Glyph.ChevronRight, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
        }
    }
}

@Composable
private fun SwitchRow(title: String, help: String?, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { change(!checked) }.padding(vertical = 6.dp)
        .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (help != null) Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(initial.hour, initial.minute, DateFormat.is24HourFormat(context))
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sched_pick_time)) },
        text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) } },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) {
            Text(stringResource(R.string.sched_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.design_cancel)) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, minDate: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // DatePicker works in UTC milliseconds at midnight.
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val minMillis = minDate?.millis()
    val selectable = remember(minMillis) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = minMillis == null || utcTimeMillis >= minMillis
        }
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.millis(), selectableDates = selectable)
    DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
            }, enabled = state.selectedDateMillis != null) { Text(stringResource(R.string.sched_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.design_cancel)) } }) {
        DatePicker(state, title = { Text(stringResource(R.string.sched_choose_date), Modifier.padding(start = 24.dp, top = 16.dp)) })
    }
}
