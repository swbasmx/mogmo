package com.swbasmx.mogmo.ui.savings

import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Movimiento
import java.time.LocalDate
import java.time.YearMonth

internal data class SavingsProjection(val month: YearMonth, val pastDeadline: Boolean)

internal fun savingsProjection(
    movements: List<Movimiento>,
    goal: Long,
    saved: Long,
    deadline: Long?,
    currentMonth: YearMonth
): SavingsProjection? {
    if (goal <= saved) return null
    val contributions = movements.filter { it.categoria == Categoria.APORTE }
    if (contributions.isEmpty()) return null
    val observedMonths = contributions.map { YearMonth.from(LocalDate.ofEpochDay(it.fecha)) }.distinct().size
    val average = contributions.sumOf { it.montoCentavos } / observedMonths
    if (average <= 0L) return null
    val remaining = goal - saved
    val months = remaining / average + if (remaining % average > 0) 1 else 0
    val projected = currentMonth.plusMonths(months.coerceAtLeast(1))
    val late = deadline?.let { projected.isAfter(YearMonth.from(LocalDate.ofEpochDay(it))) } ?: false
    return SavingsProjection(projected, late)
}
