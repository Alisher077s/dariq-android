package kz.aiu.dariq.ui

import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry
import kz.aiu.dariq.data.Medicine
import kz.aiu.dariq.data.Schedule
import kz.aiu.dariq.data.ScheduleRow
import kz.aiu.dariq.domain.Weekdays
import kz.aiu.dariq.journal.Article
import kz.aiu.dariq.translate
import java.time.LocalDate
import java.time.ZoneId

/**
 * Fictional data for UI tests. Names are marked as test records and no text is a real
 * instruction or recommendation; nothing here comes from OpenFDA or a live RSS feed.
 */
object UiFixtures {
    val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
    /** Text of a `tr("…")` key as the app shows it in the current locale. */
    fun tr(key: String): String = translate(context, key)

    val zone: ZoneId = ZoneId.systemDefault()
    val today: LocalDate = LocalDate.now(zone)

    fun medicine(id: String = "test-1", name: String = "Тестовый препарат А") = Medicine(
        id = id, name = name, generic = "Тестовое вещество", manufacturer = "Учебный производитель",
        ingredients = "Тестовый компонент", indications = "Текст-заглушка для проверки интерфейса.",
        warnings = "Текст-заглушка предупреждения.", contraindications = "")

    fun schedule(id: String = "sched-1", hour: Int = 9, dosage: String = "Тестовая запись дозировки",
        enabled: Boolean = true) = Schedule(id = id, medicineId = "test-1", dosage = dosage, hour = hour, minute = 0,
        weekdays = Weekdays.ALL_MASK, startDate = today.minusDays(3).toString(), endDate = null, zoneId = zone.id,
        enabled = enabled)

    fun row(schedule: Schedule = schedule(), name: String = "Тестовый препарат А") = ScheduleRow(schedule, name)

    fun article(n: Int, category: String = "Препараты", bookmarked: Boolean = false) = Article(
        link = "https://example.test/journal/$n", title = "Тестовый материал $n", summary = "Краткое описание тестового материала $n.",
        source = "Тестовый источник", category = category, publishedAt = System.currentTimeMillis() - n * 3_600_000L,
        imageUrl = null, bookmarked = bookmarked)
}
