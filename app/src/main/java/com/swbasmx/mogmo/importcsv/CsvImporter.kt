package com.swbasmx.mogmo.importcsv

import android.content.Context
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Direccion
import com.swbasmx.mogmo.model.ImportAccountGroup
import com.swbasmx.mogmo.model.ImportPreview
import com.swbasmx.mogmo.model.ImportRow
import com.swbasmx.mogmo.util.Dates
import com.swbasmx.mogmo.util.Money
import java.io.InputStream

object CsvImporter {

    const val PLANTILLA =
        "id_externo,cuenta,tipo_cuenta,direccion,icono,categoria,subcategoria,concepto,fecha,monto,cantidad,unidad,nota\n"

    fun parse(input: InputStream, context: Context? = null): ImportPreview {
        val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            .removePrefix("\uFEFF")
        val delimiter = detectDelimiter(text)
        val rows = parseRows(text, delimiter)
        if (rows.isEmpty()) {
            return ImportPreview(emptyList(), listOf(msg(context, R.string.csv_empty)))
        }

        val header = rows.first().map { it.trim().lowercase() }
        val errors = mutableListOf<String>()
        val required = listOf("cuenta", "tipo_cuenta", "categoria", "concepto", "fecha", "monto")
        val missing = required.filter { it !in header }
        if (missing.isNotEmpty()) {
            return ImportPreview(
                emptyList(),
                listOf(msg(context, R.string.csv_missing_columns, missing.joinToString(", ")))
            )
        }

        fun col(name: String): Int = header.indexOf(name)

        val groups = linkedMapOf<String, GroupBuilder>()
        val vistos = mutableMapOf<String, MutableSet<String>>()

        rows.drop(1).forEachIndexed { index, row ->
            val numero = index + 2
            if (row.all { it.isBlank() }) return@forEachIndexed

            fun value(name: String): String {
                val position = col(name)
                return if (position >= 0) row.getOrNull(position)?.trim().orEmpty() else ""
            }

            val cuentaNombre = value("cuenta")
            if (cuentaNombre.isBlank()) {
                errors.add(msg(context, R.string.csv_row_account_missing, numero))
                return@forEachIndexed
            }

            val tipo = when (value("tipo_cuenta").uppercase()) {
                "INVERSION", "INVERSIÓN" -> CuentaTipo.INVERSION
                "DEUDA" -> CuentaTipo.DEUDA
                "AHORRO", "META", "SAVINGS" -> CuentaTipo.AHORRO
                else -> {
                    errors.add(msg(context, R.string.csv_row_type_invalid, numero, value("tipo_cuenta")))
                    return@forEachIndexed
                }
            }

            val meta = value("meta").let {
                if (it.isBlank()) null else Money.parseStrictCsv(it)
            }
            val fechaMeta = value("fecha_meta").let {
                if (it.isBlank()) null else Dates.parseIso(it)
            }
            if (tipo == CuentaTipo.AHORRO && meta == null) {
                errors.add(msg(context, R.string.csv_row_amount_invalid, numero, value("meta")))
                return@forEachIndexed
            }

            val direccion = if (tipo == CuentaTipo.DEUDA) {
                when (value("direccion").uppercase()) {
                    "", "DEBO" -> Direccion.DEBO
                    "ME_DEBEN", "ME DEBEN" -> Direccion.ME_DEBEN
                    else -> {
                        errors.add(msg(context, R.string.csv_row_direction_invalid, numero, value("direccion")))
                        return@forEachIndexed
                    }
                }
            } else null
            val icono = value("icono").ifBlank {
                when (tipo) {
                    CuentaTipo.DEUDA -> "debt"
                    CuentaTipo.AHORRO -> "savings"
                    else -> "money"
                }
            }
            val key = cuentaNombre.lowercase()
            val builder = groups.getOrPut(key) {
                GroupBuilder(cuentaNombre, tipo, icono, direccion).also { b ->
                    b.metaCentavos = meta ?: 0
                    b.fechaMeta = fechaMeta
                }
            }
            if (builder.metaCentavos == 0L && meta != null) builder.metaCentavos = meta
            if (builder.fechaMeta == null && fechaMeta != null) builder.fechaMeta = fechaMeta
            if (tipo == CuentaTipo.AHORRO &&
                value("categoria").isBlank() &&
                value("concepto").isBlank() &&
                value("fecha").isBlank() &&
                value("monto").isBlank()
            ) {
                return@forEachIndexed
            }

            val categoria = Categoria.deNombre(value("categoria"))
            if (categoria == null || categoria !in Categoria.paraTipo(tipo)) {
                errors.add(msg(context, R.string.csv_row_category_invalid, numero, value("categoria"), tipo.name))
                return@forEachIndexed
            }

            val concepto = value("concepto")
            if (concepto.isBlank()) {
                errors.add(msg(context, R.string.csv_row_concept_missing, numero))
                return@forEachIndexed
            }

            val fecha = Dates.parseIso(value("fecha"))
            if (fecha == null) {
                errors.add(msg(context, R.string.csv_row_date_invalid, numero, value("fecha")))
                return@forEachIndexed
            }

            val monto = Money.parseStrictCsv(value("monto"))
            if (monto == null || monto <= 0) {
                errors.add(msg(context, R.string.csv_row_amount_invalid, numero, value("monto")))
                return@forEachIndexed
            }

            val idExterno = value("id_externo").ifBlank { null }

            if (builder.tipo != tipo) {
                errors.add(msg(context, R.string.csv_row_mixed_types, numero, cuentaNombre))
                return@forEachIndexed
            }
            if (tipo == CuentaTipo.DEUDA && builder.direccion != direccion) {
                errors.add(msg(context, R.string.csv_row_mixed_directions, numero, cuentaNombre))
                return@forEachIndexed
            }

            if (idExterno != null) {
                val set = vistos.getOrPut(key) { mutableSetOf() }
                if (!set.add(idExterno)) {
                    errors.add(msg(context, R.string.csv_row_duplicate_id, numero, idExterno))
                    return@forEachIndexed
                }
            }

            val cantidad = value("cantidad")
                .replace(',', '.')
                .toDoubleOrNull()

            builder.rows.add(
                ImportRow(
                    idExterno = idExterno,
                    categoria = categoria,
                    subcategoria = value("subcategoria").ifBlank { null },
                    concepto = concepto,
                    fecha = fecha,
                    montoCentavos = monto,
                    cantidad = cantidad,
                    unidad = value("unidad").ifBlank { null },
                    nota = value("nota").ifBlank { null }
                )
            )
        }

        val result = groups.values
            .filter { it.rows.isNotEmpty() || it.metaCentavos > 0 }
            .map {
                ImportAccountGroup(
                    nombre = it.nombre,
                    tipo = it.tipo,
                    icono = it.icono,
                    direccion = it.direccion,
                    rows = it.rows,
                    metaCentavos = it.metaCentavos,
                    fechaMeta = it.fechaMeta
                )
            }
        return ImportPreview(result, errors)
    }

    private fun msg(context: Context?, resId: Int, vararg args: Any): String {
        return context?.getString(resId, *args) ?: "Error"
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        var comma = 0
        var semicolon = 0
        var tab = 0
        var inQuotes = false
        for (c in firstLine) {
            if (c == '"') inQuotes = !inQuotes
            if (!inQuotes) {
                when (c) {
                    ',' -> comma++
                    ';' -> semicolon++
                    '\t' -> tab++
                }
            }
        }
        return when {
            semicolon > comma && semicolon >= tab -> ';'
            tab > comma && tab > semicolon -> '\t'
            else -> ','
        }
    }

    private fun parseRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                        field.append('"')
                        i++
                    }

                    c == '"' -> inQuotes = false
                    else -> field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        row.add(field.toString())
                        field.setLength(0)
                    }

                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') i++
                        row.add(field.toString())
                        field.setLength(0)
                        if (row.any { it.isNotBlank() }) rows.add(row)
                        row = mutableListOf()
                    }

                    '\n' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        if (row.any { it.isNotBlank() }) rows.add(row)
                        row = mutableListOf()
                    }

                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    private data class GroupBuilder(
        val nombre: String,
        val tipo: CuentaTipo,
        val icono: String,
        val direccion: Direccion?,
        val rows: MutableList<ImportRow> = mutableListOf(),
        var metaCentavos: Long = 0,
        var fechaMeta: Long? = null
    )
}
