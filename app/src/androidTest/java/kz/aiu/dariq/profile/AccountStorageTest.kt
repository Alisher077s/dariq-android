package kz.aiu.dariq.profile

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.Medicine
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class AccountStorageTest {
    @Test fun savedMedicinesAreSeparatedByAccount() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun owner() = UUID.randomUUID().toString().replace("-", "")
        val first = owner()
        val second = owner()
        val a = DariqDatabase.forOwner(context, first)
        val b = DariqDatabase.forOwner(context, second)
        try {
            a.dao().insertMedicine(Medicine("test", "Example", "", "", "", "", "", "", saved = true))
            assertEquals(1, a.dao().saved().first().size)
            assertEquals(0, b.dao().saved().first().size)
        } finally {
            a.close()
            b.close()
            context.deleteDatabase("dariq_${first}.db")
            context.deleteDatabase("dariq_${second}.db")
        }
    }
}
