package com.swbasmx.mogmo.util

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object Dates {

    private fun full() = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault())
    private fun short() = DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault())
    private fun month() = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())

    fun today(): Long = LocalDate.now().toEpochDay()

    fun format(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(full())

    fun formatShort(epochDay: Long): String =
        LocalDate.ofEpochDay(epochDay).format(short()).replace(".", "")

    fun monthLabel(epochDay: Long): String {
        val text = LocalDate.ofEpochDay(epochDay).format(month()).replace(".", "")
        return text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }

    fun yearMonth(epochDay: Long): YearMonth = YearMonth.from(LocalDate.ofEpochDay(epochDay))

    fun parseIso(text: String): Long? {
        return try {
            LocalDate.parse(text.trim()).toEpochDay()
        } catch (_: Exception) {
            null
        }
    }

    fun iso(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()
}
