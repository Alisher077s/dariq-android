package kz.aiu.dariq.journal

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

/** A quoted tip with where it came from. Only tips verified against the source page are bundled. */
data class SafetyTip(
    val original: String,
    val translation: String?,
    val source: String,
    val url: String,
    val currentAsOf: LocalDate,
    val checkedOn: LocalDate,
)

object SafetyTips {
    fun parse(json: String, language: String): List<SafetyTip> {
        val root = JSONObject(json)
        val array = root.getJSONArray("tips")
        return (0 until array.length()).map { index ->
            val tip = array.getJSONObject(index)
            SafetyTip(tip.getString("en"), tip.optString(language).takeIf { language != "en" && it.isNotBlank() },
                root.getString("source"), root.getString("url"), LocalDate.parse(root.getString("currentAsOf")),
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
