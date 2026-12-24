package com.swbasmx.mogmo.ui.movements

import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.MovimientoGlobal

internal enum class MovementFilter { ALL, EXPENSES, INCOMES, DEBTS }

internal fun filterMovements(
    movements: List<MovimientoGlobal>,
    filter: MovementFilter,
    search: String
): List<MovimientoGlobal> {
    val query = search.trim()
    return movements.asSequence().filter { item ->
        val movement = item.movimiento
        val byCategory = when (filter) {
            MovementFilter.ALL -> true
            MovementFilter.EXPENSES -> movement.categoria == Categoria.GASTO || movement.categoria == Categoria.GASTO_EXTRA
            MovementFilter.INCOMES -> movement.categoria == Categoria.INGRESO
            MovementFilter.DEBTS -> movement.categoria == Categoria.CARGO || movement.categoria == Categoria.ABONO
        }
        byCategory && (query.isEmpty() ||
            movement.concepto.contains(query, ignoreCase = true) ||
            item.cuentaNombre.contains(query, ignoreCase = true) ||
            movement.subcategoria?.contains(query, ignoreCase = true) == true ||
            movement.nota?.contains(query, ignoreCase = true) == true)
    }.sortedWith(compareByDescending<MovimientoGlobal> { it.movimiento.fecha }
        .thenByDescending { it.movimiento.id }).toList()
}
