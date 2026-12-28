package kz.aiu.dariq.data.catalog

import kz.aiu.dariq.data.MedicineSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MedicineCatalogTest {
    @Test fun registerEntryKeepsKazakhstanSourceAndRegistrationFacts() {
        val medicine = CatalogEntry(
            registrationNumber = "ЛП-123-KZ",
            tradeName = "Мысал",
            inn = "мысал заты",
            form = "таблеткалар",
            manufacturer = "Қазақстан Фарм",
            country = "ҚАЗАҚСТАН",
            registrationDate = "4.3.2025",
            expiryDate = "04.03.2030",
            status = "Белсенді",
        ).toMedicine()

        assertNotNull(medicine)
        assertEquals(67, medicine!!.id.length)
        assertEquals(true, medicine.id.startsWith("kz:"))
        assertEquals(MedicineSource.KAZAKHSTAN_REGISTER, medicine.source)
        assertEquals("20250304", medicine.labelDate)
        assertEquals("20300304", medicine.registrationExpiryDate)
        assertEquals("таблеткалар", medicine.form)
        assertEquals("Белсенді", medicine.registrationStatus)
        assertEquals("", medicine.warnings)
    }
}
