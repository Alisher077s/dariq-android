package kz.aiu.dariq.journal

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

/** A short, localized DariQ summary tied to the official source that supports it. */
data class SafetyTip(
    val category: String,
    val text: String,
    val source: String,
    val url: String,
    val checkedOn: LocalDate,
)

object SafetyTips {
    fun parse(json: String, language: String): List<SafetyTip> {
        val root = JSONObject(json)
        val array = root.getJSONArray("tips")
        return (0 until array.length()).map { index ->
            val tip = array.getJSONObject(index)
            val localized = tip.optString(language).takeIf { it.isNotBlank() } ?: tip.getString("en")
            val category = tip.optString("category_$language").takeIf { it.isNotBlank() } ?: tip.getString("category_en")
            val source = tip.optString("source_$language").takeIf { it.isNotBlank() } ?: tip.getString("source_en")
            SafetyTip(category, localized, source, tip.getString("url"),
                LocalDate.parse(root.getString("checkedOn")))
        }
    }

    fun ofDay(tips: List<SafetyTip>, day: LocalDate): SafetyTip? =
        if (tips.isEmpty()) null else tips[day.dayOfYear % tips.size]

    fun today(context: Context, language: String): SafetyTip? = runCatching {
        val json = context.assets.open("safety_tips.json").bufferedReader().use { it.readText() }
        ofDay(parse(json, language), LocalDate.now())
    }.getOrNull()
}
