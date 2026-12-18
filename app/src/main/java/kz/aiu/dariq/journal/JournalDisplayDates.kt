package kz.aiu.dariq.journal

import java.text.DateFormat
import java.util.Date

internal fun articleDate(at: Long): String = if (at > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at)) else "—"

/** Keep the source headline intact in the reader while making all-caps feed titles easier to scan. */
internal fun displayHeadline(title: String): String {
    val letters = title.filter(Char::isLetter)
    if (letters.length < 8 || letters.any(Char::isLowerCase)) return title
    val names = mapOf("казахстан" to "Казахстан", "туркестан" to "Туркестан",
        "астана" to "Астана", "алматы" to "Алматы", "рк" to "РК")
    val sentence = title.lowercase(java.util.Locale.ROOT)
    return Regex("[\\p{L}]+").replace(sentence) { match ->
        val word = match.value
        val name = names.entries.firstOrNull { word.startsWith(it.key) }
        if (name != null) name.value + word.drop(name.key.length) else word
    }.replaceFirstChar { it.titlecase(java.util.Locale.ROOT) }
}
