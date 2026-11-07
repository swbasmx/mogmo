package com.swbasmx.finanzas

import com.swbasmx.finanzas.export.SheetBuilder
import com.swbasmx.finanzas.export.XlStyle
import com.swbasmx.finanzas.export.XlsxImage
import com.swbasmx.finanzas.export.XlsxWriter
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Base64
import java.util.zip.ZipFile

class XlsxWriterTest {

    @Test
    fun generaUnXlsxConHojasEstilosYGrafica() {
        val sheet = SheetBuilder("Cerdos")
        sheet.width(1, 14.0)
        sheet.width(2, 34.0)
        sheet.width(5, 16.0)

        sheet.text(1, 1, "CONTROL DE CERDOS", XlStyle.TITLE)
        sheet.merge("A1:F1")
        sheet.text(2, 1, "Registro de inversión, gastos y rentabilidad", XlStyle.SUBTITLE)
        sheet.merge("A2:F2")
        sheet.text(4, 1, "RESUMEN", XlStyle.SECTION)
        sheet.merge("A4:F4")
        sheet.text(5, 1, "Inversión total", XlStyle.LABEL)
        sheet.money(5, 2, 270000L)
        sheet.text(6, 1, "FECHA", XlStyle.HEADER)
        sheet.text(6, 2, "CONCEPTO", XlStyle.HEADER)
        sheet.text(6, 5, "MONTO", XlStyle.HEADER)
        sheet.date(7, 1, LocalDate.of(2026, 9, 28).toEpochDay())
        sheet.text(7, 2, "Compra de 2 cerdos", XlStyle.NORMAL)
        sheet.money(7, 5, 270000L)

        val png = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        )
        sheet.images.add(XlsxImage(png, 8, 0, 800L * 9525L, 360L * 9525L))

        val chart = SheetBuilder("Gráfica")
        chart.text(1, 1, "PANEL DE CERDOS", XlStyle.TITLE)
        chart.merge("A1:H1")
        chart.images.add(XlsxImage(png, 8, 0, 800L * 9525L, 360L * 9525L))

        val file = File("/tmp/finanzas_xlsx_test.xlsx")
        file.outputStream().use { XlsxWriter(listOf(sheet, chart)).write(it) }
        assertTrue(file.length() > 0)

        ZipFile(file).use { zip ->
            assertNotNull(zip.getEntry("[Content_Types].xml"))
            assertNotNull(zip.getEntry("_rels/.rels"))
            assertNotNull(zip.getEntry("xl/workbook.xml"))
            assertNotNull(zip.getEntry("xl/styles.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet1.xml"))
            assertNotNull(zip.getEntry("xl/worksheets/sheet2.xml"))
            assertNotNull(zip.getEntry("xl/drawings/drawing1.xml"))
            assertNotNull(zip.getEntry("xl/drawings/_rels/drawing1.xml.rels"))
            assertNotNull(zip.getEntry("xl/media/image1_1.png"))

            val sheetXml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml"))
                .bufferedReader().readText()
            assertTrue(sheetXml.contains("CONTROL DE CERDOS"))
            assertTrue(sheetXml.contains("<drawing"))
            assertTrue(sheetXml.contains("mergeCell"))

            val workbook = zip.getInputStream(zip.getEntry("xl/workbook.xml"))
                .bufferedReader().readText()
            assertTrue(workbook.contains("Cerdos"))
            assertTrue(workbook.contains("Gráfica"))

            val styles = zip.getInputStream(zip.getEntry("xl/styles.xml"))
                .bufferedReader().readText()
            assertTrue(styles.contains("formatCode=\"&quot;\$&quot;#,##0.00\""))
        }
    }
}
