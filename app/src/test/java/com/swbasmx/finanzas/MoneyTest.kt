package com.swbasmx.finanzas

import com.swbasmx.finanzas.util.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun parseaFormatosComunes() {
        assertEquals(270000L, Money.parseInput("2,700"))
        assertEquals(270000L, Money.parseInput("2.700"))
        assertEquals(123456L, Money.parseInput("1234.56"))
        assertEquals(123456L, Money.parseInput("1234,56"))
        assertEquals(123456L, Money.parseInput("1,234.56"))
        assertEquals(123456L, Money.parseInput("$1,234.56"))
    }

    @Test
    fun rechazaValoresInvalidos() {
        assertNull(Money.parseInput(""))
        assertNull(Money.parseInput("abc"))
    }

    @Test
    fun formateaMonedaYPorcentaje() {
        assertEquals("$2,700.00", Money.format(270000L))
        assertEquals("49.4%", Money.formatPercent(49.4))
    }
}
