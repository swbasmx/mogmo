package com.swbasmx.mogmo.ui.debt

import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Movimiento
import org.junit.Assert.assertEquals
import org.junit.Test

class DebtBalancePointsTest {
    @Test fun chargesAndPaymentsBuildChronologicalBalance() {
        val movements = listOf(
            Movimiento(id = 3, cuentaId = 1, categoria = Categoria.ABONO, concepto = "Pago", fecha = 12, montoCentavos = 400),
            Movimiento(id = 2, cuentaId = 1, categoria = Categoria.CARGO, concepto = "Cargo", fecha = 11, montoCentavos = 300),
            Movimiento(id = 1, cuentaId = 1, categoria = Categoria.CARGO, concepto = "Inicio", fecha = 10, montoCentavos = 900)
        )
        val points = debtBalancePoints(movements, "Start")
        assertEquals("Start", points.first().label)
        assertEquals(listOf(0L, 900L, 1200L, 800L), points.map { it.value })
    }

    @Test fun emptyHistoryStartsAtZero() {
        assertEquals(listOf(0L), debtBalancePoints(emptyList(), "Start").map { it.value })
    }
}
