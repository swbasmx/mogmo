package com.swbasmx.mogmo.ui.movements

import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.model.MovimientoGlobal
import org.junit.Assert.assertEquals
import org.junit.Test

class MovementFilteringTest {
    private fun entry(id: Long, category: Categoria, date: Long = 1, note: String? = null) =
        MovimientoGlobal(
            Movimiento(id = id, cuentaId = 1, categoria = category, concepto = "Compra $id",
                fecha = date, montoCentavos = 100, subcategoria = "Tienda", nota = note),
            cuentaNombre = "Casa", cuentaTipo = CuentaTipo.INVERSION
        )

    @Test fun filtersExpensesAndDebtsWithoutMixingCategories() {
        val entries = listOf(
            entry(1, Categoria.GASTO), entry(2, Categoria.GASTO_EXTRA),
            entry(3, Categoria.INGRESO), entry(4, Categoria.CARGO),
            entry(5, Categoria.ABONO), entry(6, Categoria.APORTE)
        )
        assertEquals(listOf(2L, 1L), filterMovements(entries, MovementFilter.EXPENSES, "").map { it.movimiento.id })
        assertEquals(listOf(5L, 4L), filterMovements(entries, MovementFilter.DEBTS, "").map { it.movimiento.id })
        assertEquals(listOf(3L), filterMovements(entries, MovementFilter.INCOMES, "").map { it.movimiento.id })
        assertEquals(6, filterMovements(entries, MovementFilter.ALL, "").size)
    }

    @Test fun searchesConceptAccountSubcategoryAndNoteIgnoringCaseAndSpaces() {
        val item = entry(1, Categoria.GASTO, note = "Urgente")
        for (term in listOf(" COMPRA ", "casa", "tIEnDa", "URGENTE")) {
            assertEquals(listOf(item), filterMovements(listOf(item), MovementFilter.ALL, term))
        }
        assertEquals(emptyList<MovimientoGlobal>(), filterMovements(listOf(item), MovementFilter.ALL, "no encontrado"))
        assertEquals(emptyList<MovimientoGlobal>(), filterMovements(listOf(item), MovementFilter.DEBTS, "casa"))
    }

    @Test fun newestDateComesFirstAndEqualDatesHaveStableOrder() {
        val entries = listOf(entry(1, Categoria.GASTO, 10), entry(2, Categoria.GASTO, 11), entry(3, Categoria.GASTO, 10))
        assertEquals(listOf(2L, 3L, 1L), filterMovements(entries, MovementFilter.ALL, "").map { it.movimiento.id })
    }
}
