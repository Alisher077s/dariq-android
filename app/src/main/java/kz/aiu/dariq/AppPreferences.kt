package kz.aiu.dariq

import android.content.Context
import androidx.core.content.edit
import java.util.Locale

object AppPreferences {
    private const val FILE = "appearance"
    fun language(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("language", "system") ?: "system"
    fun theme(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("theme", "system") ?: "system"
    fun save(context: Context, language: String, theme: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
            putString("language", language).putString("theme", theme)
        }
    }
    fun localized(context: Context): Context {
        val language = language(context)
        val configuration = android.content.res.Configuration(context.resources.configuration)
        val locale = if (language == "system") configuration.locales[0] else Locale.forLanguageTag(language)
        Locale.setDefault(locale)
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }
}
