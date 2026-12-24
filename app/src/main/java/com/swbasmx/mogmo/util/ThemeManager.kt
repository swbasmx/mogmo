package com.swbasmx.mogmo.util

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.model.Accent

object ThemeManager {

    fun applyNightMode(context: Context) {
        val mode = when (AppSettings.prefs.tema) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun applyAccent(activity: Activity) {
        val accent = Accent.fromKey(AppSettings.prefs.accent)
        activity.theme.applyStyle(accent.overlayRes, true)
    }

    fun applyLanguage(language: String) {
        val locales = when (language) {
            "es" -> LocaleListCompat.forLanguageTags("es")
            "en" -> LocaleListCompat.forLanguageTags("en")
            else -> LocaleListCompat.getEmptyLocaleList()
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun currentAccent(): Accent = Accent.fromKey(AppSettings.prefs.accent)
}
