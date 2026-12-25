package kz.aiu.dariq.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate

class ScheduleValidationTest {
    private val start = LocalDate.parse("2026-12-23")

    private fun errors(dosage: String = "1 таблетка", hour: Int = 9, minute: Int = 0, days: Set<java.time.DayOfWeek> = setOf(MONDAY),
        end: LocalDate? = null, zone: String = "Asia/Almaty") =
        ScheduleValidation.validate(dosage, hour, minute, days, start, end, zone)

    @Test fun validInputHasNoErrors() {
        assertTrue(errors().isEmpty())
        assertTrue(errors(end = start).isEmpty())
    }

    @Test fun endBeforeStartIsRejected() {
        assertEquals(listOf(ScheduleError.END_BEFORE_START), errors(end = start.minusDays(1)))
    }

    @Test fun emptyWeekdaysAreRejected() {
        assertEquals(listOf(ScheduleError.NO_WEEKDAYS), errors(days = emptySet()))
    }

    @Test fun blankAndLongDosageAreRejected() {
        assertEquals(listOf(ScheduleError.DOSAGE_EMPTY), errors(dosage = "   "))
        assertEquals(listOf(ScheduleError.DOSAGE_TOO_LONG), errors(dosage = "x".repeat(201)))
    }

    @Test fun invalidTimeAndZoneAreRejected() {
        assertEquals(listOf(ScheduleError.TIME_INVALID), errors(hour = 24))
        assertEquals(listOf(ScheduleError.TIME_INVALID), errors(minute = -1))
        assertEquals(listOf(ScheduleError.ZONE_INVALID), errors(zone = "Mars/Base"))
    }
}
