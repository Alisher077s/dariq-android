package kz.aiu.dariq

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * Language and theme. From Android 13 the system owns the app language, so the choice made here and
 * the one in system settings are the same; older versions keep it in preferences.
 */
object AppPreferences {
    private const val FILE = "appearance"
    private fun preferences(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun language(context: Context): String {
        if (Build.VERSION.SDK_INT >= 33) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            return if (locales.isEmpty) "system" else locales[0].language
        }
        return preferences(context).getString("language", "system") ?: "system"
    }

    fun theme(context: Context) = preferences(context).getString("theme", "system") ?: "system"

    fun save(context: Context, language: String, theme: String) {
        preferences(context).edit { putString("theme", theme) }
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (language == "system") LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language)
        } else preferences(context).edit { putString("language", language) }
    }

    /** Hands a language chosen before Android 13 (for example, before a system update) to the system once. */
    fun migrateToSystemLocale(context: Context) {
        if (Build.VERSION.SDK_INT < 33) return
        val old = preferences(context).getString("language", null) ?: return
        preferences(context).edit { remove("language") }
        val manager = context.getSystemService(LocaleManager::class.java)
        if (old != "system" && manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(old)
    }

    fun localized(context: Context): Context {
        val configuration = android.content.res.Configuration(context.resources.configuration)
        // On 13+ the configuration already carries the per-app language.
        val chosen = if (Build.VERSION.SDK_INT >= 33) "system" else language(context)
        val locale = if (chosen == "system") configuration.locales[0] else Locale.forLanguageTag(chosen)
        Locale.setDefault(locale)
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }
}
