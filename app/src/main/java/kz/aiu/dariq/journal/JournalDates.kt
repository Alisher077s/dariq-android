package kz.aiu.dariq.journal

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

fun publicationTime(value: String): Long = try {
    ZonedDateTime.parse(value.trim(), DateTimeFormatter.ofPattern("EEE, dd MMM uuuu HH:mm:ss z", Locale.US)).toInstant().toEpochMilli()
} catch (_: Exception) { 0L }
