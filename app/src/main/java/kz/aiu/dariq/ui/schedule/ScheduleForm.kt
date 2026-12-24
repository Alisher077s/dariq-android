package kz.aiu.dariq.ui.schedule

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.ScheduleInput
import kz.aiu.dariq.domain.ScheduleError
import kz.aiu.dariq.domain.ScheduleValidation
import kz.aiu.dariq.domain.Weekdays
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

enum class FormField { DOSAGE, TIMES, WEEKDAYS, END_DATE }

enum class FormProblem { REQUIRED, TOO_LONG, DUPLICATE_TIME, NO_TIME, NO_WEEKDAYS, END_BEFORE_START }

/**
 * What the user has typed into the schedule editor. Pure Kotlin so validation and the
 * conversion to [ScheduleInput] are tested on the JVM. Several [times] create several
 * schedules, the agreed model for more than one intake a day; editing keeps one time.
 */
data class ScheduleForm(
    val dosage: String,
    val times: List<LocalTime>,
    val weekdays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val enabled: Boolean,
    val zoneId: String,
    val editing: Boolean,
) {
    val indefinite: Boolean get() = endDate == null

    /** Field errors shown next to each field; empty when the form can be saved. */
    fun problems(): Map<FormField, FormProblem> = buildMap {
        val text = dosage.trim()
        if (text.isEmpty()) put(FormField.DOSAGE, FormProblem.REQUIRED)
        else if (text.codePointCount(0, text.length) > ScheduleValidation.MAX_DOSAGE) put(FormField.DOSAGE, FormProblem.TOO_LONG)
        if (times.isEmpty()) put(FormField.TIMES, FormProblem.NO_TIME)
        else if (times.toSet().size != times.size) put(FormField.TIMES, FormProblem.DUPLICATE_TIME)
        if (weekdays.isEmpty()) put(FormField.WEEKDAYS, FormProblem.NO_WEEKDAYS)
        if (endDate != null && endDate.isBefore(startDate)) put(FormField.END_DATE, FormProblem.END_BEFORE_START)
    }

    /** One input per time, sorted, in the order they will be saved. */
    fun toInputs(): List<ScheduleInput> = times.distinct().sorted().map { time ->
        ScheduleInput(dosage.trim(), time.hour, time.minute, weekdays, startDate, endDate, zoneId, enabled)
    }

    fun withTime(index: Int, time: LocalTime) = copy(times = times.toMutableList().also { it[index] = time })
    fun addTime(time: LocalTime) = copy(times = times + time)
    fun removeTime(index: Int) = copy(times = times.filterIndexed { i, _ -> i != index })
    fun toggleDay(day: DayOfWeek) = copy(weekdays = if (day in weekdays) weekdays - day else weekdays + day)

    /** A sensible next intake time: four hours after the last one, wrapping at midnight. */
    fun suggestNextTime(): LocalTime = times.maxOrNull()?.plusHours(4) ?: LocalTime.of(9, 0)

    companion object {
        fun new(today: LocalDate, zoneId: String) = ScheduleForm("", listOf(LocalTime.of(9, 0)), Weekdays.ALL,
            today, null, enabled = true, zoneId = zoneId, editing = false)

        fun from(schedule: Schedule) = ScheduleForm(schedule.dosage, listOf(LocalTime.of(schedule.hour, schedule.minute)),
            Weekdays.fromMask(schedule.weekdays), LocalDate.parse(schedule.startDate), schedule.endDate?.let(LocalDate::parse),
            schedule.enabled, schedule.zoneId, editing = true)

        /** Errors reported by the store after Save, mapped to the field that shows them. */
        fun fieldsFor(errors: List<ScheduleError>): Map<FormField, FormProblem> = buildMap {
            errors.forEach { error ->
                when (error) {
                    ScheduleError.DOSAGE_EMPTY -> put(FormField.DOSAGE, FormProblem.REQUIRED)
                    ScheduleError.DOSAGE_TOO_LONG -> put(FormField.DOSAGE, FormProblem.TOO_LONG)
                    ScheduleError.TIME_INVALID -> put(FormField.TIMES, FormProblem.NO_TIME)
                    ScheduleError.NO_WEEKDAYS -> put(FormField.WEEKDAYS, FormProblem.NO_WEEKDAYS)
                    ScheduleError.END_BEFORE_START -> put(FormField.END_DATE, FormProblem.END_BEFORE_START)
                    ScheduleError.ZONE_INVALID -> Unit
                }
            }
        }

        /** Keeps the draft across rotation and process death; values are strings and ints only. */
        val Saver: Saver<ScheduleForm, Any> = listSaver(
            save = { f ->
                listOf(f.dosage, f.times.joinToString(",") { it.toString() }, Weekdays.toMask(f.weekdays),
                    f.startDate.toString(), f.endDate?.toString().orEmpty(), f.enabled, f.zoneId, f.editing)
            },
            restore = { v ->
                ScheduleForm(v[0] as String, (v[1] as String).split(",").filter(String::isNotEmpty).map(LocalTime::parse),
                    Weekdays.fromMask(v[2] as Int), LocalDate.parse(v[3] as String),
                    (v[4] as String).takeIf(String::isNotEmpty)?.let(LocalDate::parse), v[5] as Boolean, v[6] as String,
                    v[7] as Boolean)
            })
    }
}
