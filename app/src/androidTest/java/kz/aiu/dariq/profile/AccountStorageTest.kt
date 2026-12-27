package kz.aiu.dariq.profile

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.LocalStore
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
        val a = DariqDatabase.build(context, DariqDatabase.fileName(first))
        val b = DariqDatabase.build(context, DariqDatabase.fileName(second))
        try {
            LocalStore(a).setSaved(Medicine("test", "Example", "", "", "", "", "", ""), true)
            assertEquals(1, a.medicines().saved().first().size)
            assertEquals(0, b.medicines().saved().first().size)
        } finally {
            a.close()
            b.close()
            context.deleteDatabase(DariqDatabase.fileName(first))
            context.deleteDatabase(DariqDatabase.fileName(second))
        }
    }
}
