package kz.aiu.dariq.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Locale-aware formatters for the interface language (12 h in English, 24 h in Russian and
 * Kazakh). The locale comes from LocalConfiguration, so a language change recomposes.
 */
class UiFormats(val locale: Locale, val zone: ZoneId) {
    private val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    private val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)
    private val weekdayDate = DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)

    fun time(value: LocalTime): String = value.format(time)
    fun time(hour: Int, minute: Int): String = time(LocalTime.of(hour, minute))
    fun time(at: Instant): String = at.atZone(zone).format(time)
    fun date(value: LocalDate): String = value.format(date)
    fun date(iso: String): String = runCatching { date(LocalDate.parse(iso)) }.getOrDefault(iso)
    fun dayMonth(value: LocalDate): String = value.format(dayMonth)
    fun weekdayDate(value: LocalDate): String = value.format(weekdayDate).replaceFirstChar { it.titlecase(locale) }
    fun dateTime(at: Instant): String = at.atZone(zone).let { "${it.toLocalDate().format(date)}, ${it.format(time)}" }
}

@Composable
fun rememberUiFormats(): UiFormats {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { UiFormats(locale, ZoneId.systemDefault()) }
}
