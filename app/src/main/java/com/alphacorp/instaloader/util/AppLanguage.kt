package com.alphacorp.instaloader.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import java.util.Locale

object AppLanguage {
    private const val PREFS_NAME = "insdrv_app_preferences"
    private const val LANGUAGE_KEY = "app_language"
    const val TURKISH = "tr"
    const val ENGLISH = "en"

    fun current(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(LANGUAGE_KEY, TURKISH) ?: TURKISH

    fun set(context: Context, language: String) {
        val normalized = if (language == ENGLISH) ENGLISH else TURKISH
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(LANGUAGE_KEY, normalized)
            .commit()
    }

    fun wrap(context: Context): Context {
        val locale = Locale.forLanguageTag(current(context))
        Locale.setDefault(locale)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return context.createConfigurationContext(configuration)
    }

    fun recreateActivity(context: Context) {
        var currentContext = context
        while (currentContext is ContextWrapper) {
            if (currentContext is Activity) {
                currentContext.recreate()
                return
            }
            currentContext = currentContext.baseContext
        }
    }
}
