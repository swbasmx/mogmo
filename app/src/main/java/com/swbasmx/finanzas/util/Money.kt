package com.swbasmx.finanzas.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object Money {

    fun format(centavos: Long): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = DecimalFormat("$#,##0.00;-$#,##0.00", symbols)
        return df.format(centavos / 100.0)
    }

    fun formatSigned(centavos: Long): String {
        val base = format(centavos)
        return if (centavos > 0) "+$base" else base
    }

    fun formatPercent(valor: Double): String {
        val df = DecimalFormat("0.0'%'", DecimalFormatSymbols(Locale.US))
        return df.format(valor)
    }

    fun formatQuantity(valor: Double): String {
        return if (valor % 1.0 == 0.0) {
            valor.toLong().toString()
        } else {
            DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(valor)
        }
    }

    fun parseInput(raw: String): Long? {
        var text = raw.trim()
        if (text.isEmpty()) return null
        text = text.replace("$", "")
            .replace("MXN", "", ignoreCase = true)
            .replace(" ", "")
            .replace("\u00A0", "")
        if (text.isEmpty()) return null

        val negativo = text.startsWith("-")
        if (negativo) text = text.substring(1)
        if (text.isEmpty()) return null

        val normalized = when {
            text.contains(",") && text.contains(".") -> {
                val lastComma = text.lastIndexOf(',')
                val lastDot = text.lastIndexOf('.')
                if (lastComma > lastDot) {
                    text.replace(".", "").replace(',', '.')
                } else {
                    text.replace(",", "")
                }
            }

            text.contains(",") -> {
                val parts = text.split(',')
                val digitsAfter = parts.lastOrNull()?.length ?: 0
                when {
                    parts.size > 2 -> text.replace(",", "")
                    digitsAfter in 1..2 -> text.replace(',', '.')
                    digitsAfter == 3 -> text.replace(",", "")
                    else -> return null
                }
            }

            text.contains(".") -> {
                val parts = text.split('.')
                val digitsAfter = parts.lastOrNull()?.length ?: 0
                when {
                    parts.size > 2 -> {
                        if (digitsAfter in 1..2) {
                            val decimals = parts.last()
                            val integer = parts.dropLast(1).joinToString("")
                            "$integer.$decimals"
                        } else {
                            text.replace(".", "")
                        }
                    }

                    digitsAfter in 1..2 -> text
                    digitsAfter == 3 -> text.replace(".", "")
                    else -> return null
                }
            }

            else -> text
        }

        return try {
            val value = BigDecimal(normalized).multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            if (negativo) -value else value
        } catch (_: Exception) {
            null
        }
    }

    fun parseStrictCsv(raw: String): Long? {
        val value = parseInput(raw) ?: return null
        return value
    }
}
