package com.swbasmx.mogmo.export

import com.swbasmx.mogmo.data.Repositorio
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.util.Dates
import java.io.OutputStream
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.time.YearMonth

object CsvExporter {
    private const val HEADER =
        "id_externo,cuenta,tipo_cuenta,direccion,icono,categoria,subcategoria," +
            "concepto,fecha,monto,cantidad,unidad,nota,meta,fecha_meta"

    fun export(
        repositorio: Repositorio,
        output: OutputStream,
        accountId: Long? = null,
        categories: Set<Categoria>? = null,
        month: YearMonth? = null
    ) {
        val accounts = accountId?.let {
            listOfNotNull(repositorio.obtenerCuenta(it))
        } ?: repositorio.listarCuentas()
        output.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
            writer.appendLine(HEADER)
            for (account in accounts) {
                val movements = repositorio.listarMovimientos(account.id)
                    .filter { categories == null || it.categoria in categories }
                    .filter { month == null || Dates.yearMonth(it.fecha) == month }
                    .sortedBy { it.fecha }
                if (movements.isEmpty() && categories == null && month == null) {
                    writer.appendLine(
                        row(
                            idExterno = null,
                            cuenta = account.nombre,
                            tipo = account.tipo,
                            direccion = account.direccion?.name,
                            icono = account.icono,
                            categoria = null,
                            subcategoria = null,
                            concepto = null,
                            fecha = null,
                            monto = null,
                            cantidad = null,
                            unidad = null,
                            nota = null,
                            meta = account.metaCentavos,
                            fechaMeta = account.fechaMeta
                        )
                    )
                    continue
                }
                for (m in movements) {
                    writer.appendLine(
                        row(
                            idExterno = m.idExterno,
                            cuenta = account.nombre,
                            tipo = account.tipo,
                            direccion = account.direccion?.name,
                            icono = account.icono,
                            categoria = m.categoria.name,
                            subcategoria = m.subcategoria,
                            concepto = m.concepto,
                            fecha = Dates.iso(m.fecha),
                            monto = decimal(m.montoCentavos),
                            cantidad = m.cantidad?.toString(),
                            unidad = m.unidad,
                            nota = m.nota,
                            meta = if (account.tipo == CuentaTipo.AHORRO) account.metaCentavos else null,
                            fechaMeta = if (account.tipo == CuentaTipo.AHORRO) account.fechaMeta else null
                        )
                    )
                }
            }
        }
    }

    private fun row(
        idExterno: String?,
        cuenta: String,
        tipo: CuentaTipo,
        direccion: String?,
        icono: String,
        categoria: String?,
        subcategoria: String?,
        concepto: String?,
        fecha: String?,
        monto: String?,
        cantidad: String?,
        unidad: String?,
        nota: String?,
        meta: Long?,
        fechaMeta: Long?
    ): String = listOf(
        idExterno.orEmpty(),
        cuenta,
        tipo.name,
        direccion.orEmpty(),
        icono,
        categoria.orEmpty(),
        subcategoria.orEmpty(),
        concepto.orEmpty(),
        fecha.orEmpty(),
        monto.orEmpty(),
        cantidad.orEmpty(),
        unidad.orEmpty(),
        nota.orEmpty(),
        meta?.takeIf { it > 0 }?.let { decimal(it) }.orEmpty(),
        fechaMeta?.let { Dates.iso(it) }.orEmpty()
    ).joinToString(",") { escape(it) }

    private fun decimal(centavos: Long): String =
        BigDecimal(centavos).divide(BigDecimal(100)).stripTrailingZeros().toPlainString()

    private fun escape(value: String): String {
        if (value.none { it == ',' || it == '"' || it == '\n' || it == '\r' }) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }
}
