package com.swbasmx.mogmo.ui.savings

import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Movimiento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SavingsProjectionTest {
    private val now = YearMonth.of(2026, 12)
    private fun contribution(id: Long, month: Int, amount: Long) = Movimiento(
        id = id, cuentaId = 1, categoria = Categoria.APORTE, concepto = "Aporte",
        fecha = LocalDate.of(2026, month, 1).toEpochDay(), montoCentavos = amount
    )

    @Test fun projectsRemainingAmountFromAveragePerObservedMonth() {
        val entries = listOf(contribution(1, 10, 100), contribution(2, 10, 100), contribution(3, 11, 200))
        val deadline = LocalDate.of(2027, 1, 31).toEpochDay()
        assertEquals(SavingsProjection(YearMonth.of(2027, 2), true),
            savingsProjection(entries, goal = 800, saved = 400, deadline = deadline, currentMonth = now))
    }

    @Test fun hidesProjectionWithoutHistoryOrAfterGoalIsReached() {
        val entries = listOf(contribution(1, 10, 100))
        assertNull(savingsProjection(emptyList(), 800, 0, null, now))
        assertNull(savingsProjection(entries, 800, 800, null, now))
    }
}
