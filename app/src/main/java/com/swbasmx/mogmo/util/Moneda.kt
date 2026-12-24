package com.swbasmx.mogmo.util

import androidx.annotation.StringRes
import com.swbasmx.mogmo.R
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class Moneda(
    val codigo: String,
    val simbolo: String,
    val decimales: Int,
    val locale: Locale,
    @StringRes val nombreRes: Int,
    val excelFormat: String
) {
    MXN("MXN", "$", 2, Locale("es", "MX"), R.string.currency_mxn, "\"$\"#,##0.00"),
    GTQ("GTQ", "Q", 2, Locale("es", "GT"), R.string.currency_gtq, "\"Q\"#,##0.00"),
    HNL("HNL", "L", 2, Locale("es", "HN"), R.string.currency_hnl, "\"L\"#,##0.00"),
    CRC("CRC", "₡", 2, Locale("es", "CR"), R.string.currency_crc, "\"₡\"#,##0.00"),
    PAB("PAB", "B/.", 2, Locale("es", "PA"), R.string.currency_pab, "\"B/.\"#,##0.00"),
    COP("COP", "$", 2, Locale("es", "CO"), R.string.currency_cop, "\"$\"#,##0.00"),
    PEN("PEN", "S/ ", 2, Locale("es", "PE"), R.string.currency_pen, "\"S/ \"#,##0.00"),
    CLP("CLP", "$", 0, Locale("es", "CL"), R.string.currency_clp, "\"$\"#,##0"),
    ARS("ARS", "$", 2, Locale("es", "AR"), R.string.currency_ars, "\"$\"#,##0.00"),
    BRL("BRL", "R$ ", 2, Locale("pt", "BR"), R.string.currency_brl, "\"R$ \"#,##0.00"),
    DOP("DOP", "RD$", 2, Locale("es", "DO"), R.string.currency_dop, "\"RD$\"#,##0.00"),
    PYG("PYG", "₲", 0, Locale("es", "PY"), R.string.currency_pyg, "\"₲\"#,##0"),
    UYU("UYU", "\$U ", 2, Locale("es", "UY"), R.string.currency_uyu, "\"\$U \"#,##0.00"),
    BOB("BOB", "Bs ", 2, Locale("es", "BO"), R.string.currency_bob, "\"Bs \"#,##0.00"),
    USD("USD", "US$", 2, Locale.US, R.string.currency_usd, "\"US$\"#,##0.00");

    fun format(centavos: Long): String {
        val symbols = DecimalFormatSymbols(locale)
        val pattern = if (decimales == 0) "#,##0" else "#,##0." + "0".repeat(decimales)
        val df = DecimalFormat(pattern, symbols)
        val negativo = centavos < 0
        val numero = df.format(Math.abs(centavos) / 100.0)
        return (if (negativo) "-" else "") + simbolo + numero
    }

    fun formatPlain(centavos: Long): String {
        val symbols = DecimalFormatSymbols(locale)
        val pattern = if (decimales == 0) "#,##0" else "#,##0." + "0".repeat(decimales)
        return DecimalFormat(pattern, symbols).format(centavos / 100.0)
    }

    companion object {
        val predeterminada: Moneda = MXN

        fun fromCode(code: String?): Moneda =
            entries.firstOrNull { it.codigo.equals(code, ignoreCase = true) } ?: predeterminada
    }
}

object CurrencySettings {
    var current: Moneda = Moneda.predeterminada
}
