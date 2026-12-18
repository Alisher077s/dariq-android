package kz.aiu.dariq

import kz.aiu.dariq.data.*
import kz.aiu.dariq.reminders.nextOccurrence
import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class ModuleTest {
    @Test fun nextReminderIsTomorrowAfterTime() {
        val now = ZonedDateTime.parse("2026-12-18T10:00:00+05:00[Asia/Almaty]")
        assertEquals(now.plusDays(1).toInstant().toEpochMilli(), nextOccurrence(10, 0, now))
        assertEquals(now.plusHours(1).toInstant().toEpochMilli(), nextOccurrence(11, 0, now))
    }
    @Test fun queryRemovesSearchSyntax() {
        assertEquals("(openfda.brand_name:\"A B\" OR openfda.generic_name:\"A B\")", searchExpression(" A\" B "))
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyQuery() { searchExpression("\"*") }
    @Test fun mapsMissingFieldsWithoutInventingMedicalData() {
        val label = Label("id", OpenFdaFields(listOf("Brand"), null, null), null, null, null, null)
        val medicine = label.toMedicine()!!
        assertEquals("Brand", medicine.name)
        assertEquals("", medicine.warnings)
        assertNull(label.copy(id = null).toMedicine())
    }
}
