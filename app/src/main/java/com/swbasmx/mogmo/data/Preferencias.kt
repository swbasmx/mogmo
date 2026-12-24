package com.swbasmx.mogmo.data

import android.content.Context

class Preferencias(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("mogmo_prefs", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING, value).apply()

    var idioma: String
        get() = prefs.getString(KEY_IDIOMA, "system") ?: "system"
        set(value) = prefs.edit().putString(KEY_IDIOMA, value).apply()

    var moneda: String
        get() = prefs.getString(KEY_MONEDA, "MXN") ?: "MXN"
        set(value) = prefs.edit().putString(KEY_MONEDA, value).apply()

    var tema: String
        get() = prefs.getString(KEY_TEMA, "system") ?: "system"
        set(value) = prefs.edit().putString(KEY_TEMA, value).apply()

    var accent: String
        get() = prefs.getString(KEY_ACCENT, "green") ?: "green"
        set(value) = prefs.edit().putString(KEY_ACCENT, value).apply()

    var widgetTransparent: Boolean
        get() = prefs.getBoolean(KEY_WIDGET_TRANSPARENT, false)
        set(value) = prefs.edit().putBoolean(KEY_WIDGET_TRANSPARENT, value).apply()

    private companion object {
        const val KEY_ONBOARDING = "onboarding_done"
        const val KEY_IDIOMA = "idioma"
        const val KEY_MONEDA = "moneda"
        const val KEY_TEMA = "tema"
        const val KEY_ACCENT = "accent"
        const val KEY_WIDGET_TRANSPARENT = "widget_transparent"
    }
}
