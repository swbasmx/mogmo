package com.swbasmx.finanzas.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteConstraintException
import com.swbasmx.finanzas.model.Categoria
import com.swbasmx.finanzas.model.Cuenta
import com.swbasmx.finanzas.model.CuentaTipo
import com.swbasmx.finanzas.model.Direccion
import com.swbasmx.finanzas.model.DuracionCiclo
import com.swbasmx.finanzas.model.DuracionSubcategoria
import com.swbasmx.finanzas.model.ImportAccountGroup
import com.swbasmx.finanzas.model.ImportResult
import com.swbasmx.finanzas.model.Movimiento
import com.swbasmx.finanzas.model.Resumen
import com.swbasmx.finanzas.model.TotalesGlobales
import com.swbasmx.finanzas.util.Dates

class Repositorio(context: Context) {

    private val helper = DatabaseHelper(context)
    private val db: SQLiteDatabase get() = helper.writableDatabase

    // ---------------------------------------------------------------- cuentas

    fun listarCuentas(): List<Cuenta> {
        val result = mutableListOf<Cuenta>()
        db.rawQuery(
            "SELECT * FROM cuenta WHERE archivada = 0 " +
                "ORDER BY CASE tipo WHEN 'DEUDA' THEN 0 ELSE 1 END, nombre COLLATE NOCASE",
            null
        ).use { c ->
            while (c.moveToNext()) result.add(cuentaFrom(c))
        }
        return result
    }

    fun obtenerCuenta(id: Long): Cuenta? {
        db.rawQuery("SELECT * FROM cuenta WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) cuentaFrom(c) else null
        }
    }

    fun existeNombre(nombre: String, exceptoId: Long = 0): Boolean {
        db.rawQuery(
            "SELECT 1 FROM cuenta WHERE nombre = ? COLLATE NOCASE AND id <> ? LIMIT 1",
            arrayOf(nombre, exceptoId.toString())
        ).use { c ->
            return c.moveToFirst()
        }
    }

    @Throws(SQLiteConstraintException::class)
    fun crearCuenta(cuenta: Cuenta): Long {
        val values = ContentValues().apply {
            put("tipo", cuenta.tipo.name)
            put("nombre", cuenta.nombre)
            put("icono", cuenta.icono)
            put("color", cuenta.color)
            put("direccion", cuenta.direccion?.name)
            put("usar_ingresos", if (cuenta.usarIngresos) 1 else 0)
            put("creada_en", cuenta.creadaEn)
            put("archivada", 0)
        }
        return db.insertOrThrow("cuenta", null, values)
    }

    fun actualizarCuenta(cuenta: Cuenta) {
        val values = ContentValues().apply {
            put("nombre", cuenta.nombre)
            put("icono", cuenta.icono)
            put("color", cuenta.color)
            put("direccion", cuenta.direccion?.name)
            put("usar_ingresos", if (cuenta.usarIngresos) 1 else 0)
            put("archivada", if (cuenta.archivada) 1 else 0)
        }
        db.update("cuenta", values, "id = ?", arrayOf(cuenta.id.toString()))
    }

    fun eliminarCuenta(id: Long) {
        db.delete("cuenta", "id = ?", arrayOf(id.toString()))
    }

    // ------------------------------------------------------------ movimientos

    fun listarMovimientos(cuentaId: Long): List<Movimiento> {
        val result = mutableListOf<Movimiento>()
        db.rawQuery(
            "SELECT * FROM movimiento WHERE cuenta_id = ? AND eliminado = 0 " +
                "ORDER BY fecha DESC, id DESC",
            arrayOf(cuentaId.toString())
        ).use { c ->
            while (c.moveToNext()) result.add(movimientoFrom(c))
        }
        return result
    }

    fun listarMovimientosAsc(cuentaId: Long): List<Movimiento> {
        val result = mutableListOf<Movimiento>()
        db.rawQuery(
            "SELECT * FROM movimiento WHERE cuenta_id = ? AND eliminado = 0 " +
                "ORDER BY fecha ASC, id ASC",
            arrayOf(cuentaId.toString())
        ).use { c ->
            while (c.moveToNext()) result.add(movimientoFrom(c))
        }
        return result
    }

    fun obtenerMovimiento(id: Long): Movimiento? {
        db.rawQuery("SELECT * FROM movimiento WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) movimientoFrom(c) else null
        }
    }

    fun crearMovimiento(movimiento: Movimiento): Long {
        val values = movimientoValues(movimiento)
        return db.insertOrThrow("movimiento", null, values)
    }

    fun actualizarMovimiento(movimiento: Movimiento) {
        val values = movimientoValues(movimiento).apply {
            put("editado_en", System.currentTimeMillis())
        }
        db.update("movimiento", values, "id = ?", arrayOf(movimiento.id.toString()))
    }

    fun eliminarMovimiento(id: Long) {
        val values = ContentValues().apply {
            put("eliminado", 1)
            put("editado_en", System.currentTimeMillis())
        }
        db.update("movimiento", values, "id = ?", arrayOf(id.toString()))
    }

    fun restaurarMovimiento(id: Long) {
        val values = ContentValues().apply {
            put("eliminado", 0)
            put("editado_en", System.currentTimeMillis())
        }
        db.update("movimiento", values, "id = ?", arrayOf(id.toString()))
    }

    // --------------------------------------------------------------- resumen

    fun resumen(cuentaId: Long): Resumen {
        var inversion = 0L
        var gastos = 0L
        var extra = 0L
        var ingresos = 0L
        var cargos = 0L
        var abonos = 0L
        db.rawQuery(
            "SELECT categoria, SUM(monto_centavos) AS total FROM movimiento " +
                "WHERE cuenta_id = ? AND eliminado = 0 GROUP BY categoria",
            arrayOf(cuentaId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val categoria = Categoria.deNombre(c.getString(0)) ?: continue
                val total = c.getLong(1)
                when (categoria) {
                    Categoria.INVERSION -> inversion += total
                    Categoria.GASTO -> gastos += total
                    Categoria.GASTO_EXTRA -> extra += total
                    Categoria.INGRESO -> ingresos += total
                    Categoria.CARGO -> cargos += total
                    Categoria.ABONO -> abonos += total
                }
            }
        }
        return Resumen(
            inversionTotal = inversion,
            gastos = gastos,
            gastosExtra = extra,
            ingresos = ingresos,
            cargos = cargos,
            abonos = abonos
        )
    }

    fun totalesGlobales(): TotalesGlobales {
        var deuda = 0L
        var porCobrar = 0L
        var invertido = 0L
        var utilidad = 0L
        for (cuenta in listarCuentas()) {
            val r = resumen(cuenta.id)
            when (cuenta.tipo) {
                CuentaTipo.DEUDA -> {
                    if (cuenta.direccion == Direccion.ME_DEBEN) {
                        porCobrar += r.saldoDeuda
                    } else {
                        deuda += r.saldoDeuda
                    }
                }

                CuentaTipo.INVERSION -> {
                    invertido += r.costoTotal
                    if (cuenta.usarIngresos && r.ingresos > 0) {
                        utilidad += r.utilidad
                    }
                }
            }
        }
        return TotalesGlobales(deuda, porCobrar, invertido, utilidad)
    }

    fun duraciones(cuentaId: Long): List<DuracionSubcategoria> {
        val movimientos = listarMovimientosAsc(cuentaId)
            .filter { it.categoria == Categoria.GASTO && !it.subcategoria.isNullOrBlank() }
        return movimientos
            .groupBy { it.subcategoria!!.trim() }
            .map { (subcategoria, lista) ->
                val ordenados = lista.sortedBy { it.fecha }
                val ciclos = mutableListOf<DuracionCiclo>()
                for (i in 0 until ordenados.size - 1) {
                    val dias = ordenados[i + 1].fecha - ordenados[i].fecha
                    ciclos.add(DuracionCiclo(ordenados[i].fecha, dias, enCurso = false))
                }
                if (ordenados.isNotEmpty()) {
                    val ultimo = ordenados.last()
                    val dias = (Dates.today() - ultimo.fecha).coerceAtLeast(0)
                    ciclos.add(DuracionCiclo(ultimo.fecha, dias, enCurso = true))
                }
                DuracionSubcategoria(subcategoria, ciclos)
            }
            .sortedBy { it.subcategoria.lowercase() }
    }

    // ---------------------------------------------------------- importación

    fun importar(groups: List<ImportAccountGroup>, reemplazar: Boolean): ImportResult {
        var cuentasCreadas = 0
        var insertados = 0
        var omitidos = 0

        db.beginTransaction()
        try {
            for (group in groups) {
                val existente = buscarCuentaPorNombre(group.nombre)
                val cuentaId: Long
                if (existente != null) {
                    if (existente.tipo != group.tipo) {
                        throw IllegalArgumentException(
                            "La cuenta '${group.nombre}' ya existe como ${existente.tipo.name}"
                        )
                    }
                    cuentaId = existente.id
                    if (reemplazar) {
                        db.delete("movimiento", "cuenta_id = ?", arrayOf(cuentaId.toString()))
                    }
                } else {
                    cuentaId = crearCuenta(
                        Cuenta(
                            tipo = group.tipo,
                            nombre = group.nombre,
                            icono = group.icono,
                            direccion = group.direccion,
                            usarIngresos = false
                        )
                    )
                    cuentasCreadas++
                }

                for (row in group.rows) {
                    if (!row.idExterno.isNullOrBlank() && existeIdExterno(cuentaId, row.idExterno)) {
                        omitidos++
                        continue
                    }
                    crearMovimiento(
                        Movimiento(
                            cuentaId = cuentaId,
                            idExterno = row.idExterno,
                            categoria = row.categoria,
                            subcategoria = row.subcategoria,
                            concepto = row.concepto,
                            fecha = row.fecha,
                            montoCentavos = row.montoCentavos,
                            cantidad = row.cantidad,
                            unidad = row.unidad,
                            nota = row.nota
                        )
                    )
                    insertados++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return ImportResult(cuentasCreadas, insertados, omitidos)
    }

    fun existeIdExterno(cuentaId: Long, idExterno: String): Boolean {
        db.rawQuery(
            "SELECT 1 FROM movimiento WHERE cuenta_id = ? AND id_externo = ? LIMIT 1",
            arrayOf(cuentaId.toString(), idExterno)
        ).use { c ->
            return c.moveToFirst()
        }
    }

    private fun buscarCuentaPorNombre(nombre: String): Cuenta? {
        db.rawQuery(
            "SELECT * FROM cuenta WHERE nombre = ? COLLATE NOCASE LIMIT 1",
            arrayOf(nombre)
        ).use { c ->
            return if (c.moveToFirst()) cuentaFrom(c) else null
        }
    }

    // ---------------------------------------------------------------- mappers

    private fun cuentaFrom(c: Cursor): Cuenta {
        val direccion = c.getString(c.getColumnIndexOrThrow("direccion"))
        return Cuenta(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            tipo = CuentaTipo.valueOf(c.getString(c.getColumnIndexOrThrow("tipo"))),
            nombre = c.getString(c.getColumnIndexOrThrow("nombre")),
            icono = c.getString(c.getColumnIndexOrThrow("icono")),
            color = c.getInt(c.getColumnIndexOrThrow("color")),
            direccion = direccion?.let { Direccion.valueOf(it) },
            usarIngresos = c.getInt(c.getColumnIndexOrThrow("usar_ingresos")) != 0,
            creadaEn = c.getLong(c.getColumnIndexOrThrow("creada_en")),
            archivada = c.getInt(c.getColumnIndexOrThrow("archivada")) != 0
        )
    }

    private fun movimientoFrom(c: Cursor): Movimiento {
        fun nullableString(name: String): String? {
            val idx = c.getColumnIndexOrThrow(name)
            return if (c.isNull(idx)) null else c.getString(idx)
        }

        fun nullableDouble(name: String): Double? {
            val idx = c.getColumnIndexOrThrow(name)
            return if (c.isNull(idx)) null else c.getDouble(idx)
        }

        return Movimiento(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            cuentaId = c.getLong(c.getColumnIndexOrThrow("cuenta_id")),
            idExterno = nullableString("id_externo"),
            categoria = Categoria.valueOf(c.getString(c.getColumnIndexOrThrow("categoria"))),
            subcategoria = nullableString("subcategoria"),
            concepto = c.getString(c.getColumnIndexOrThrow("concepto")),
            fecha = c.getLong(c.getColumnIndexOrThrow("fecha")),
            montoCentavos = c.getLong(c.getColumnIndexOrThrow("monto_centavos")),
            cantidad = nullableDouble("cantidad"),
            unidad = nullableString("unidad"),
            nota = nullableString("nota"),
            creadoEn = c.getLong(c.getColumnIndexOrThrow("creado_en")),
            editadoEn = if (c.isNull(c.getColumnIndexOrThrow("editado_en"))) null
            else c.getLong(c.getColumnIndexOrThrow("editado_en")),
            eliminado = c.getInt(c.getColumnIndexOrThrow("eliminado")) != 0
        )
    }

    private fun movimientoValues(m: Movimiento): ContentValues = ContentValues().apply {
        put("cuenta_id", m.cuentaId)
        put("id_externo", m.idExterno)
        put("categoria", m.categoria.name)
        put("subcategoria", m.subcategoria)
        put("concepto", m.concepto)
        put("fecha", m.fecha)
        put("monto_centavos", m.montoCentavos)
        put("cantidad", m.cantidad)
        put("unidad", m.unidad)
        put("nota", m.nota)
        put("creado_en", m.creadoEn)
        put("editado_en", m.editadoEn)
        put("eliminado", if (m.eliminado) 1 else 0)
    }
}
