package kz.aiu.dariq.ui.schedule

import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.domain.ScheduleError
import kz.aiu.dariq.domain.ScheduleValidation
import kz.aiu.dariq.domain.Weekdays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class ScheduleFormTest {
    private val today = LocalDate.of(2026, 12, 21)
    private val blank = ScheduleForm.new(today, "Asia/Almaty")

    @Test fun newFormNeedsDosageOnly() {
        assertEquals(mapOf(FormField.DOSAGE to FormProblem.REQUIRED), blank.problems())
        assertTrue(blank.copy(dosage = " Тестовая запись ").problems().isEmpty())
        assertTrue(blank.indefinite)
    }

    @Test fun dosageLengthIsLimited() {
        val long = blank.copy(dosage = "x".repeat(ScheduleValidation.MAX_DOSAGE + 1))
        assertEquals(FormProblem.TOO_LONG, long.problems()[FormField.DOSAGE])
    }

    @Test fun reportsEveryFieldNextToIt() {
        val form = blank.copy(dosage = "1", times = emptyList(), weekdays = emptySet(), endDate = today.minusDays(1))
        assertEquals(mapOf(FormField.TIMES to FormProblem.NO_TIME, FormField.WEEKDAYS to FormProblem.NO_WEEKDAYS,
            FormField.END_DATE to FormProblem.END_BEFORE_START), form.problems())
    }

    @Test fun duplicateTimesAreRejected() {
        val form = blank.copy(dosage = "1").addTime(LocalTime.of(9, 0))
        assertEquals(FormProblem.DUPLICATE_TIME, form.problems()[FormField.TIMES])
    }

    @Test fun sameDayEndIsAllowed() {
        assertTrue(blank.copy(dosage = "1", endDate = today).problems().isEmpty())
    }

    @Test fun eachTimeBecomesOneSortedInput() {
        val form = blank.copy(dosage = " 1 tablet ", weekdays = setOf(DayOfWeek.MONDAY))
            .withTime(0, LocalTime.of(21, 0)).addTime(LocalTime.of(8, 30))
        val inputs = form.toInputs()
        assertEquals(listOf(8 to 30, 21 to 0), inputs.map { it.hour to it.minute })
        assertTrue(inputs.all { it.dosage == "1 tablet" && it.weekdays == setOf(DayOfWeek.MONDAY) && it.zoneId == "Asia/Almaty" })
    }

    @Test fun editKeepsScheduleValues() {
        val schedule = Schedule(medicineId = "m", dosage = "Тестовая запись", hour = 7, minute = 5,
            weekdays = Weekdays.toMask(setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY)), startDate = "2026-12-01",
            endDate = "2027-01-31", zoneId = "Asia/Almaty", enabled = false)
        val form = ScheduleForm.from(schedule)
        assertEquals(listOf(LocalTime.of(7, 5)), form.times)
        assertEquals(setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY), form.weekdays)
        assertEquals(LocalDate.of(2027, 1, 31), form.endDate)
        assertFalse(form.enabled)
        assertTrue(form.editing)
    }

    @Test fun toggleDayAndSuggestTime() {
        val form = blank.toggleDay(DayOfWeek.SUNDAY)
        assertFalse(DayOfWeek.SUNDAY in form.weekdays)
        assertTrue(DayOfWeek.SUNDAY in form.toggleDay(DayOfWeek.SUNDAY).weekdays)
        assertEquals(LocalTime.of(13, 0), blank.suggestNextTime())
        assertEquals(LocalTime.of(2, 0), blank.withTime(0, LocalTime.of(22, 0)).suggestNextTime())
    }

    @Test fun storeErrorsMapToFields() {
        assertEquals(mapOf(FormField.WEEKDAYS to FormProblem.NO_WEEKDAYS, FormField.END_DATE to FormProblem.END_BEFORE_START),
            ScheduleForm.fieldsFor(listOf(ScheduleError.NO_WEEKDAYS, ScheduleError.END_BEFORE_START, ScheduleError.ZONE_INVALID)))
    }
}
