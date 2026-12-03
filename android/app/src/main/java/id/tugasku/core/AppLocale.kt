package id.tugasku.core

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(val tag: String) { SYSTEM(""), INDONESIAN("in"), ENGLISH("en") }

/**
 * In-app language choice. Android 13+ stores it in the system (it also shows under the app's
 * system settings and recreates activities itself); older versions keep it in prefs and wrap each
 * activity's context.
 */
object AppLocale {
    private const val PREFS = "locale"
    private const val KEY = "tag"

    fun current(context: Context): AppLanguage {
        val tag = if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
        } else {
            stored(context)
        }
        // Java reports Indonesian as either "in" (legacy) or "id".
        return when (tag.substringBefore(',').substringBefore('-')) {
            "" -> AppLanguage.SYSTEM
            "in", "id" -> AppLanguage.INDONESIAN
            else -> AppLanguage.ENGLISH
        }
    }

    fun set(activity: Activity, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (language == AppLanguage.SYSTEM) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language.tag)
        } else {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language.tag).commit()
            activity.recreate()
        }
    }

    /** Call from attachBaseContext; a no-op on Android 13+ where the system applies the locale. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = stored(base).ifEmpty { return base }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config)
    }

    private fun stored(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
}
