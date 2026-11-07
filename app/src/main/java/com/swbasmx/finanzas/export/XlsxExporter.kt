package com.swbasmx.finanzas.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import com.swbasmx.finanzas.R
import com.swbasmx.finanzas.model.Categoria
import com.swbasmx.finanzas.model.Cuenta
import com.swbasmx.finanzas.model.CuentaTipo
import com.swbasmx.finanzas.model.DuracionSubcategoria
import com.swbasmx.finanzas.model.Movimiento
import com.swbasmx.finanzas.model.Resumen
import com.swbasmx.finanzas.ui.chart.BarChartView
import com.swbasmx.finanzas.ui.chart.ChartBar
import com.swbasmx.finanzas.ui.chart.ChartPoint
import com.swbasmx.finanzas.ui.chart.ChartSlice
import com.swbasmx.finanzas.ui.chart.DonutChartView
import com.swbasmx.finanzas.ui.chart.LineChartView
import com.swbasmx.finanzas.util.Dates
import com.swbasmx.finanzas.util.Money
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class AccountExportData(
    val cuenta: Cuenta,
    val movimientos: List<Movimiento>,
    val resumen: Resumen,
    val duraciones: List<DuracionSubcategoria>
)

class XlsxExporter(private val context: Context) {

    fun export(data: AccountExportData, output: OutputStream) {
        val accountSheet = buildAccountSheet(data)
        val chartSheet = buildChartSheet(data)
        XlsxWriter(listOf(accountSheet, chartSheet)).write(output)
    }

    private fun buildAccountSheet(data: AccountExportData): SheetBuilder {
        val cuenta = data.cuenta
        val sheet = SheetBuilder(cuenta.nombre)
        val isDebt = cuenta.tipo == CuentaTipo.DEUDA

        if (isDebt) {
            sheet.width(1, 14.0)
            sheet.width(2, 12.0)
            sheet.width(3, 34.0)
            sheet.width(4, 16.0)
            sheet.width(5, 30.0)
        } else {
            sheet.width(1, 14.0)
            sheet.width(2, 34.0)
            sheet.width(3, 10.0)
            sheet.width(4, 10.0)
            sheet.width(5, 16.0)
            sheet.width(6, 30.0)
        }

        sheet.text(1, 1, cuenta.nombre.uppercase(Locale("es", "MX")), XlStyle.TITLE)
        sheet.merge("A1:F1")
        sheet.text(
            2,
            1,
            if (isDebt) "Registro de cargos y abonos" else "Registro de inversión, gastos y rentabilidad",
            XlStyle.SUBTITLE
        )
        sheet.merge("A2:F2")

        sheet.text(4, 1, "RESUMEN", XlStyle.SECTION)
        sheet.merge("A4:F4")

        val resumen = data.resumen
        var summaryRow = 5
        if (isDebt) {
            summaryRow = filaResumen(sheet, summaryRow, "Saldo pendiente", "", XlStyle.MONEY_BOLD, money = resumen.saldoDeuda)
            summaryRow = filaResumen(sheet, summaryRow, "Total cargado", "", XlStyle.MONEY, money = resumen.cargos)
            summaryRow = filaResumen(sheet, summaryRow, "Total abonado", "", XlStyle.MONEY, money = resumen.abonos)
            summaryRow = filaResumen(sheet, summaryRow, "% pagado", "", XlStyle.PERCENT, percent = resumen.porcentajePagado)
            filaResumen(
                sheet,
                summaryRow,
                "Dirección",
                if (cuenta.direccion?.name == "ME_DEBEN") "Me deben" else "Debo",
                XlStyle.NORMAL
            )
        } else {
            summaryRow = filaResumen(sheet, summaryRow, "Inversión total", "", XlStyle.MONEY, money = resumen.inversionTotal)
            summaryRow = filaResumen(sheet, summaryRow, "Gastos", "", XlStyle.MONEY, money = resumen.gastos)
            summaryRow = filaResumen(sheet, summaryRow, "Gastos extra", "", XlStyle.MONEY, money = resumen.gastosExtra)
            summaryRow = filaResumen(sheet, summaryRow, "Costo total", "", XlStyle.MONEY_BOLD, money = resumen.costoTotal)
            if (cuenta.usarIngresos) {
                summaryRow = filaResumen(sheet, summaryRow, "Ingresos", "", XlStyle.MONEY, money = resumen.ingresos)
                summaryRow = filaResumen(sheet, summaryRow, "Utilidad", "", XlStyle.MONEY, money = resumen.utilidad)
                summaryRow = filaResumen(sheet, summaryRow, "ROI", "", XlStyle.PERCENT, percent = resumen.roi)
                summaryRow = filaResumen(sheet, summaryRow, "Recuperado", "", XlStyle.PERCENT, percent = resumen.recuperado)
                filaResumen(sheet, summaryRow, "Estado", if (resumen.utilidad >= 0) "Rentable" else "En recuperación", XlStyle.NORMAL)
            } else {
                filaResumen(sheet, summaryRow, "Rentabilidad", "Pendiente de ingresos", XlStyle.NORMAL)
            }
        }

        var row = summaryRow + 2
        if (isDebt) {
            row = agregarSeccion(
                sheet = sheet,
                row = row,
                titulo = "MOVIMIENTOS",
                total = resumen.saldoDeuda,
                movimientos = data.movimientos.sortedBy { it.fecha },
                isDebt = true
            )
        } else {
            val categorias = listOf(
                Categoria.INVERSION to resumen.inversionTotal,
                Categoria.GASTO to resumen.gastos,
                Categoria.GASTO_EXTRA to resumen.gastosExtra
            ) + if (cuenta.usarIngresos) {
                listOf(Categoria.INGRESO to resumen.ingresos)
            } else {
                emptyList()
            }

            for ((categoria, total) in categorias) {
                val movimientos = data.movimientos
                    .filter { it.categoria == categoria }
                    .sortedBy { it.fecha }
                row = agregarSeccion(
                    sheet = sheet,
                    row = row,
                    titulo = tituloCategoria(categoria),
                    total = total,
                    movimientos = movimientos,
                    isDebt = false
                )
            }

            if (data.duraciones.isNotEmpty()) {
                row = agregarDuraciones(sheet, row, data.duraciones)
            }
        }

        sheet.text(
            row + 1,
            1,
            "Generado por Finanzas el ${Dates.format(Dates.today())} a las " +
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) +
                ". Montos en MXN.",
            XlStyle.NOTE
        )
        sheet.merge("A${row + 1}:F${row + 1}")
        return sheet
    }

    private fun filaResumen(
        sheet: SheetBuilder,
        row: Int,
        label: String,
        value: String,
        valueStyle: Int,
        money: Long? = null,
        percent: Double? = null
    ): Int {
        sheet.text(row, 1, label, XlStyle.LABEL)
        when {
            money != null -> sheet.money(row, 2, money, valueStyle)
            percent != null -> sheet.percent(row, 2, percent, valueStyle)
            else -> sheet.text(row, 2, value, valueStyle)
        }
        return row + 1
    }

    private fun agregarSeccion(
        sheet: SheetBuilder,
        row: Int,
        titulo: String,
        total: Long,
        movimientos: List<Movimiento>,
        isDebt: Boolean
    ): Int {
        var r = row
        sheet.text(r, 1, titulo, XlStyle.SECTION)
        sheet.merge("A$r:F$r")
        r++

        if (isDebt) {
            listOf("FECHA", "TIPO", "CONCEPTO", "MONTO", "NOTA").forEachIndexed { index, value ->
                sheet.text(r, index + 1, value, XlStyle.HEADER)
            }
            r++
            movimientos.forEach { m ->
                sheet.date(r, 1, m.fecha)
                sheet.text(r, 2, com.swbasmx.finanzas.util.Labels.categoriaCorta(m.categoria), XlStyle.NORMAL)
                sheet.text(r, 3, m.concepto, XlStyle.NORMAL)
                sheet.money(r, 4, m.montoCentavos)
                sheet.text(r, 5, m.nota.orEmpty(), XlStyle.NORMAL)
                r++
            }
            sheet.text(r, 1, "Saldo pendiente", XlStyle.TOTAL_LABEL)
            sheet.merge("A$r:C$r")
            sheet.money(r, 4, total, XlStyle.TOTAL_MONEY)
            sheet.text(r, 5, "", XlStyle.TOTAL_LABEL)
            r += 2
        } else {
            listOf("FECHA", "CONCEPTO", "CANTIDAD", "UNIDAD", "MONTO", "NOTA").forEachIndexed { index, value ->
                sheet.text(r, index + 1, value, XlStyle.HEADER)
            }
            r++
            movimientos.forEach { m ->
                sheet.date(r, 1, m.fecha)
                sheet.text(r, 2, m.concepto, XlStyle.NORMAL)
                if (m.cantidad == null) {
                    sheet.text(r, 3, "", XlStyle.CENTER)
                } else {
                    sheet.number(r, 3, m.cantidad, XlStyle.CENTER)
                }
                sheet.text(r, 4, m.unidad.orEmpty(), XlStyle.CENTER)
                sheet.money(r, 5, m.montoCentavos)
                sheet.text(r, 6, m.nota.orEmpty(), XlStyle.NORMAL)
                r++
            }
            sheet.text(r, 1, "Subtotal", XlStyle.TOTAL_LABEL)
            sheet.merge("A$r:D$r")
            sheet.money(r, 5, total, XlStyle.TOTAL_MONEY)
            sheet.text(r, 6, "", XlStyle.TOTAL_LABEL)
            r += 2
        }
        return r
    }

    private fun agregarDuraciones(
        sheet: SheetBuilder,
        row: Int,
        duraciones: List<DuracionSubcategoria>
    ): Int {
        var r = row
        sheet.text(r, 1, "DURACIÓN ENTRE COMPRAS", XlStyle.SECTION)
        sheet.merge("A$r:F$r")
        r++

        for (duracion in duraciones) {
            sheet.text(r, 1, duracion.subcategoria, XlStyle.LABEL)
            sheet.merge("A$r:D$r")
            r++

            listOf("COMPRA", "FECHA", "DÍAS", "ESTADO").forEachIndexed { index, value ->
                sheet.text(r, index + 1, value, XlStyle.HEADER)
            }
            r++

            duracion.ciclos.forEachIndexed { index, ciclo ->
                sheet.text(r, 1, "C${index + 1}", XlStyle.CENTER)
                sheet.date(r, 2, ciclo.fechaCompra)
                sheet.number(r, 3, ciclo.dias.toDouble(), XlStyle.INTEGER)
                sheet.text(r, 4, if (ciclo.enCurso) "En curso" else "Cerrado", XlStyle.CENTER)
                r++
            }

            sheet.text(r, 1, "Promedio cerrados", XlStyle.TOTAL_LABEL)
            sheet.merge("A$r:B$r")
            sheet.text(r, 3, String.format(Locale.US, "%.1f", duracion.promedioCerrados), XlStyle.CENTER)
            sheet.text(r, 4, "${duracion.cerrados.size} ciclos", XlStyle.TOTAL_LABEL)
            r += 2
        }
        return r
    }

    private fun tituloCategoria(categoria: Categoria): String = when (categoria) {
        Categoria.INVERSION -> "INVERSIÓN TOTAL"
        Categoria.GASTO -> "GASTOS"
        Categoria.GASTO_EXTRA -> "GASTOS EXTRA"
        Categoria.INGRESO -> "INGRESOS"
        else -> com.swbasmx.finanzas.util.Labels.categoria(categoria).uppercase()
    }

    private fun buildChartSheet(data: AccountExportData): SheetBuilder {
        val cuenta = data.cuenta
        val sheet = SheetBuilder(if (cuenta.nombre.equals("Gráfica", ignoreCase = true)) "Gráficas" else "Gráfica")
        for (col in 1..8) sheet.width(col, 18.0)

        sheet.text(1, 1, "PANEL DE ${cuenta.nombre.uppercase(Locale("es", "MX"))}", XlStyle.TITLE)
        sheet.merge("A1:H1")
        sheet.text(2, 1, "Resumen y gráficas de la cuenta", XlStyle.SUBTITLE)
        sheet.merge("A2:H2")

        val resumen = data.resumen
        if (cuenta.tipo == CuentaTipo.DEUDA) {
            tarjeta(sheet, 4, 1, "SALDO PENDIENTE", Money.format(resumen.saldoDeuda))
            tarjeta(sheet, 4, 3, "TOTAL CARGADO", Money.format(resumen.cargos))
            tarjeta(sheet, 4, 5, "TOTAL ABONADO", Money.format(resumen.abonos))
            tarjeta(sheet, 4, 7, "% PAGADO", Money.formatPercent(resumen.porcentajePagado))
            tarjeta(sheet, 6, 1, "DIRECCIÓN", if (cuenta.direccion?.name == "ME_DEBEN") "Me deben" else "Debo")
            tarjeta(sheet, 6, 3, "MOVIMIENTOS", data.movimientos.size.toString())
        } else {
            tarjeta(sheet, 4, 1, "INVERSIÓN TOTAL", Money.format(resumen.inversionTotal))
            tarjeta(sheet, 4, 3, "GASTOS", Money.format(resumen.gastos))
            tarjeta(sheet, 4, 5, "GASTOS EXTRA", Money.format(resumen.gastosExtra))
            tarjeta(sheet, 4, 7, "COSTO TOTAL", Money.format(resumen.costoTotal))
            if (cuenta.usarIngresos) {
                tarjeta(sheet, 6, 1, "INGRESOS", Money.format(resumen.ingresos))
                tarjeta(sheet, 6, 3, "UTILIDAD", Money.formatSigned(resumen.utilidad))
                tarjeta(sheet, 6, 5, "ROI", Money.formatPercent(resumen.roi))
                tarjeta(sheet, 6, 7, "RECUPERADO", Money.formatPercent(resumen.recuperado))
            } else {
                tarjeta(sheet, 6, 1, "RENTABILIDAD", "Pendiente")
            }
        }

        val images = mutableListOf<Pair<ByteArray, Int>>()
        if (cuenta.tipo == CuentaTipo.INVERSION) {
            val donut = donutImage(resumen)
            if (donut != null) images.add(donut)
            val barras = barrasImage(data.movimientos)
            if (barras != null) images.add(barras)
        } else {
            val linea = lineaImage(data.movimientos)
            if (linea != null) images.add(linea)
        }

        var imageRow = 8
        for ((png, heightPx) in images) {
            sheet.images.add(
                XlsxImage(
                    png = png,
                    row = imageRow,
                    col = 0,
                    widthEmu = 800L * 9525L,
                    heightEmu = heightPx.toLong() * 9525L
                )
            )
            imageRow += 22
        }

        sheet.text(imageRow + 1, 1, "Gráficas generadas por Finanzas. Montos en MXN.", XlStyle.NOTE)
        sheet.merge("A${imageRow + 1}:H${imageRow + 1}")
        return sheet
    }

    private fun tarjeta(sheet: SheetBuilder, row: Int, col: Int, label: String, value: String) {
        sheet.text(row, col, label, XlStyle.LABEL)
        sheet.text(row + 1, col, value, XlStyle.MONEY_BOLD)
    }

    private fun donutImage(resumen: Resumen): Pair<ByteArray, Int>? {
        val slices = mutableListOf<ChartSlice>()
        if (resumen.inversionTotal > 0) {
            slices.add(ChartSlice("Inversión", resumen.inversionTotal, context.getColor(R.color.chart_1)))
        }
        if (resumen.gastos > 0) {
            slices.add(ChartSlice("Gastos", resumen.gastos, context.getColor(R.color.chart_2)))
        }
        if (resumen.gastosExtra > 0) {
            slices.add(ChartSlice("Extras", resumen.gastosExtra, context.getColor(R.color.chart_3)))
        }
        if (slices.isEmpty()) return null
        val view = DonutChartView(context).apply { setData(slices) }
        return render(view, 800, 360) to 360
    }

    private fun barrasImage(movimientos: List<Movimiento>): Pair<ByteArray, Int>? {
        val costos = movimientos.filter {
            it.categoria == Categoria.INVERSION ||
                it.categoria == Categoria.GASTO ||
                it.categoria == Categoria.GASTO_EXTRA
        }
        if (costos.isEmpty()) return null
        val porMes = costos.groupBy { Dates.yearMonth(it.fecha) }
            .mapValues { (_, lista) -> lista.sumOf { it.montoCentavos } }
            .toList()
            .sortedBy { it.first }
            .takeLast(6)
        val bars = porMes.map { (mes, total) ->
            ChartBar(Dates.monthLabel(mes.atDay(1).toEpochDay()), total)
        }
        val view = BarChartView(context).apply { setData(bars) }
        return render(view, 800, 320) to 320
    }

    private fun lineaImage(movimientos: List<Movimiento>): Pair<ByteArray, Int>? {
        if (movimientos.isEmpty()) return null
        val puntos = mutableListOf<ChartPoint>()
        var saldo = 0L
        puntos.add(ChartPoint("Inicio", 0))
        movimientos.sortedBy { it.fecha }.forEach { m ->
            saldo += if (m.categoria == Categoria.CARGO) m.montoCentavos else -m.montoCentavos
            puntos.add(ChartPoint(Dates.formatShort(m.fecha), saldo))
        }
        val view = LineChartView(context).apply { setData(puntos) }
        return render(view, 800, 360) to 360
    }

    private fun render(view: View, widthPx: Int, heightPx: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, widthPx, heightPx)
        view.draw(canvas)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
