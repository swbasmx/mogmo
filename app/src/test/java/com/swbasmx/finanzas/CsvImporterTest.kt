package com.swbasmx.finanzas

import com.swbasmx.finanzas.importcsv.CsvImporter
import com.swbasmx.finanzas.model.Categoria
import com.swbasmx.finanzas.model.CuentaTipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvImporterTest {

    private val csv = """
        id_externo,cuenta,tipo_cuenta,direccion,icono,categoria,subcategoria,concepto,fecha,monto,cantidad,unidad,nota
        cerdos-001,Cerdos,INVERSION,,pig,INVERSION,,Compra de 2 cerdos,2026-09-28,2700,2,cerdos,Compra inicial
        cerdos-002,Cerdos,INVERSION,,pig,GASTO,Alimento,Compra de alimento,2026-09-28,270,20,,Unidad no especificada
        cerdos-003,Cerdos,INVERSION,,pig,GASTO,Alimento,Compra de alimento,2026-10-12,260,20,,Unidad no especificada
        cerdos-004,Cerdos,INVERSION,,pig,GASTO,Alimento,Compra de alimento,2026-10-21,275,20,,Unidad no especificada
        cerdos-005,Cerdos,INVERSION,,pig,GASTO,Alimento,Compra de alimento,2026-10-30,260,20,,Unidad no especificada
        cerdos-006,Cerdos,INVERSION,,pig,GASTO_EXTRA,,Medicamentos por diarrea,2026-10-28,250,,,Imprevisto
    """.trimIndent()

    @Test
    fun importaElArchivoDeCerdos() {
        val preview = CsvImporter.parse(csv.byteInputStream(Charsets.UTF_8))
        assertEquals(0, preview.errors.size)
        assertEquals(1, preview.totalCuentas)
        assertEquals(6, preview.totalMovimientos)

        val group = preview.groups.first()
        assertEquals("Cerdos", group.nombre)
        assertEquals(CuentaTipo.INVERSION, group.tipo)
        assertEquals("pig", group.icono)
        assertEquals(6, group.rows.size)

        val inversion = group.rows.first { it.categoria == Categoria.INVERSION }
        assertEquals(270000L, inversion.montoCentavos)
        assertEquals(LocalDate.of(2026, 9, 28).toEpochDay(), inversion.fecha)

        val gastos = group.rows.filter { it.categoria == Categoria.GASTO }
        assertEquals(4, gastos.size)
        assertEquals(106500L, gastos.sumOf { it.montoCentavos })
        assertTrue(gastos.all { it.subcategoria == "Alimento" })

        val extra = group.rows.first { it.categoria == Categoria.GASTO_EXTRA }
        assertEquals(25000L, extra.montoCentavos)
        assertEquals(401500L, group.rows.sumOf { it.montoCentavos })
    }
}
