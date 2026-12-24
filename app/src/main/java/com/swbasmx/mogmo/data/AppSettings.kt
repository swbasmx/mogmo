package com.swbasmx.mogmo.data

import android.content.Context
import com.swbasmx.mogmo.util.CurrencySettings
import com.swbasmx.mogmo.util.Moneda

object AppSettings {
    lateinit var prefs: Preferencias
        private set

    fun init(context: Context) {
        prefs = Preferencias(context)
        CurrencySettings.current = Moneda.fromCode(prefs.moneda)
    }

    fun setMoneda(code: String) {
        prefs.moneda = code
        CurrencySettings.current = Moneda.fromCode(code)
    }

    fun setAccent(key: String) {
        prefs.accent = key
    }

    fun setTema(key: String) {
        prefs.tema = key
    }

    fun setIdioma(key: String) {
        prefs.idioma = key
    }

    fun setWidgetTransparent(value: Boolean) {
        prefs.widgetTransparent = value
    }
}
