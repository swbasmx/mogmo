package com.swbasmx.mogmo.ui.debt

import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.ui.chart.ChartPoint
import com.swbasmx.mogmo.util.Dates

internal fun debtBalancePoints(movements: List<Movimiento>, startLabel: String): List<ChartPoint> {
    var balance = 0L
    return listOf(ChartPoint(startLabel, 0L)) + movements.sortedBy { it.fecha }.map { movement ->
        balance += if (movement.categoria == Categoria.CARGO) movement.montoCentavos else -movement.montoCentavos
        ChartPoint(Dates.formatShort(movement.fecha), balance)
    }
}
