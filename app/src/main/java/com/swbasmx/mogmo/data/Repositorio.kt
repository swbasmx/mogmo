package com.swbasmx.mogmo.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteConstraintException
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.Cuenta
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Direccion
import com.swbasmx.mogmo.model.DuracionCiclo
import com.swbasmx.mogmo.model.DuracionSubcategoria
import com.swbasmx.mogmo.model.ImportAccountGroup
import com.swbasmx.mogmo.model.ImportResult
import com.swbasmx.mogmo.model.Movimiento
import com.swbasmx.mogmo.model.MovimientoGlobal
import com.swbasmx.mogmo.model.Resumen
import com.swbasmx.mogmo.model.TotalesGlobales
import com.swbasmx.mogmo.util.AccountImageStore
import com.swbasmx.mogmo.util.Dates
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import android.util.Base64
import java.util.UUID

class Repositorio(context: Context) {

    private val appContext = context.applicationContext
    private val helper = DatabaseHelper(context)
    private val db: SQLiteDatabase get() = helper.writableDatabase

    fun close() {
        helper.close()
    }

    // ---------------------------------------------------------------- cuentas

    fun listarCuentas(): List<Cuenta> {
        val result = mutableListOf<Cuenta>()
        db.rawQuery(
            "SELECT * FROM cuenta WHERE archivada = 0 " +
                "ORDER BY CASE tipo WHEN 'DEUDA' THEN 0 WHEN 'AHORRO' THEN 1 ELSE 2 END, " +
                "nombre COLLATE NOCASE",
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
            put("imagen", cuenta.imagen)
            put("meta_centavos", cuenta.metaCentavos)
            put("fecha_meta", cuenta.fechaMeta)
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
            put("imagen", cuenta.imagen)
            put("meta_centavos", cuenta.metaCentavos)
            put("fecha_meta", cuenta.fechaMeta)
            put("usar_ingresos", if (cuenta.usarIngresos) 1 else 0)
            put("archivada", if (cuenta.archivada) 1 else 0)
        }
        db.update("cuenta", values, "id = ?", arrayOf(cuenta.id.toString()))
    }

    fun eliminarCuenta(id: Long) {
        val imagen = obtenerCuenta(id)?.imagen
        db.delete("cuenta", "id = ?", arrayOf(id.toString()))
        AccountImageStore.delete(imagen)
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

    fun listarTodosMovimientos(): List<MovimientoGlobal> {
        val result = mutableListOf<MovimientoGlobal>()
        db.rawQuery(
            "SELECT m.*, c.nombre AS cuenta_nombre, c.tipo AS cuenta_tipo " +
                "FROM movimiento m JOIN cuenta c ON c.id = m.cuenta_id " +
                "WHERE m.eliminado = 0 ORDER BY m.fecha DESC, m.id DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val movimiento = movimientoFrom(c)
                result.add(
                    MovimientoGlobal(
                        movimiento = movimiento,
                        cuentaNombre = c.getString(c.getColumnIndexOrThrow("cuenta_nombre")),
                        cuentaTipo = CuentaTipo.valueOf(
                            c.getString(c.getColumnIndexOrThrow("cuenta_tipo"))
                        )
                    )
                )
            }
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
        var aportes = 0L
        var retiros = 0L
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
                    Categoria.APORTE -> aportes += total
                    Categoria.RETIRO -> retiros += total
                }
            }
        }
        return Resumen(
            inversionTotal = inversion,
            gastos = gastos,
            gastosExtra = extra,
            ingresos = ingresos,
            cargos = cargos,
            abonos = abonos,
            aportes = aportes,
            retiros = retiros
        )
    }

    fun totalesGlobales(): TotalesGlobales {
        var deuda = 0L
        var porCobrar = 0L
        var invertido = 0L
        var utilidad = 0L
        var ahorrado = 0L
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

                CuentaTipo.AHORRO -> ahorrado += r.ahorrado
            }
        }
        return TotalesGlobales(deuda, porCobrar, invertido, utilidad, ahorrado)
    }

    fun sugerenciasConcepto(cuentaId: Long, categoria: Categoria): List<String> {
        return sugerencias(
            "SELECT concepto AS valor, COUNT(*) c, MAX(fecha) f FROM movimiento " +
                "WHERE cuenta_id = ? AND categoria = ? AND eliminado = 0 AND concepto <> '' " +
                "GROUP BY concepto ORDER BY c DESC, f DESC LIMIT 20",
            arrayOf(cuentaId.toString(), categoria.name)
        )
    }

    fun sugerenciasSubcategoria(cuentaId: Long, categoria: Categoria): List<String> {
        return if (categoria == Categoria.GASTO) {
            sugerencias(
                "SELECT subcategoria AS valor, COUNT(*) c, MAX(fecha) f FROM movimiento " +
                    "WHERE cuenta_id = ? AND categoria IN (?, ?) AND eliminado = 0 " +
                    "AND subcategoria IS NOT NULL AND subcategoria <> '' " +
                    "GROUP BY subcategoria ORDER BY c DESC, f DESC LIMIT 20",
                arrayOf(cuentaId.toString(), Categoria.GASTO.name, Categoria.GASTO_EXTRA.name)
            )
        } else {
            sugerencias(
                "SELECT subcategoria AS valor, COUNT(*) c, MAX(fecha) f FROM movimiento " +
                    "WHERE cuenta_id = ? AND categoria = ? AND eliminado = 0 " +
                    "AND subcategoria IS NOT NULL AND subcategoria <> '' " +
                    "GROUP BY subcategoria ORDER BY c DESC, f DESC LIMIT 20",
                arrayOf(cuentaId.toString(), categoria.name)
            )
        }
    }

    fun sugerenciasUnidad(cuentaId: Long): List<String> {
        return sugerencias(
            "SELECT unidad AS valor, COUNT(*) c, MAX(fecha) f FROM movimiento " +
                "WHERE cuenta_id = ? AND eliminado = 0 " +
                "AND unidad IS NOT NULL AND unidad <> '' " +
                "GROUP BY unidad ORDER BY c DESC, f DESC LIMIT 20",
            arrayOf(cuentaId.toString())
        )
    }

    private fun sugerencias(sql: String, args: Array<String>): List<String> {
        val result = mutableListOf<String>()
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) result.add(c.getString(0))
        }
        return result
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
                    if (group.tipo == CuentaTipo.AHORRO && group.metaCentavos > 0) {
                        actualizarCuenta(
                            existente.copy(
                                metaCentavos = group.metaCentavos,
                                fechaMeta = group.fechaMeta
                            )
                        )
                    }
                } else {
                    cuentaId = crearCuenta(
                        Cuenta(
                            tipo = group.tipo,
                            nombre = group.nombre,
                            icono = group.icono,
                            direccion = group.direccion,
                            metaCentavos = group.metaCentavos,
                            fechaMeta = group.fechaMeta,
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
        val imagen = c.getString(c.getColumnIndexOrThrow("imagen"))
        return Cuenta(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            tipo = CuentaTipo.valueOf(c.getString(c.getColumnIndexOrThrow("tipo"))),
            nombre = c.getString(c.getColumnIndexOrThrow("nombre")),
            icono = c.getString(c.getColumnIndexOrThrow("icono")),
            color = c.getInt(c.getColumnIndexOrThrow("color")),
            direccion = direccion?.let { Direccion.valueOf(it) },
            imagen = imagen,
            metaCentavos = c.getLong(c.getColumnIndexOrThrow("meta_centavos")),
            fechaMeta = c.isNull(c.getColumnIndexOrThrow("fecha_meta")).let {
                if (it) null else c.getLong(c.getColumnIndexOrThrow("fecha_meta"))
            },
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
    // --------------------------------------------------------------- sync

    fun exportSnapshot(): JSONObject {
        val accounts = JSONArray()
        val movements = JSONArray()
        for (cuenta in listarCuentasParaRespaldo()) {
            val imageBytes = cuenta.imagen
                ?.let { File(it) }
                ?.takeIf { it.isFile && it.length() <= 2_000_000 }
                ?.readBytes()
            accounts.put(JSONObject().apply {
                put("id", cuenta.id)
                put("tipo", cuenta.tipo.name)
                put("nombre", cuenta.nombre)
                put("icono", cuenta.icono)
                put("color", cuenta.color)
                put("direccion", cuenta.direccion?.name ?: JSONObject.NULL)
                put("imagenBase64", imageBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) } ?: JSONObject.NULL)
                put("metaCentavos", cuenta.metaCentavos)
                put("fechaMeta", cuenta.fechaMeta ?: JSONObject.NULL)
                put("usarIngresos", cuenta.usarIngresos)
                put("creadaEn", cuenta.creadaEn)
                put("archivada", cuenta.archivada)
            })
            for (m in listarMovimientos(cuenta.id)) {
                movements.put(JSONObject().apply {
                    put("id", m.id)
                    put("cuentaId", m.cuentaId)
                    put("idExterno", m.idExterno ?: JSONObject.NULL)
                    put("categoria", m.categoria.name)
                    put("subcategoria", m.subcategoria ?: JSONObject.NULL)
                    put("concepto", m.concepto)
                    put("fecha", m.fecha)
                    put("montoCentavos", m.montoCentavos)
                    put("cantidad", m.cantidad ?: JSONObject.NULL)
                    put("unidad", m.unidad ?: JSONObject.NULL)
                    put("nota", m.nota ?: JSONObject.NULL)
                    put("creadoEn", m.creadoEn)
                    put("editadoEn", m.editadoEn ?: JSONObject.NULL)
                })
            }
        }
        return JSONObject().apply {
            put("schema", 3)
            put("exportedAt", System.currentTimeMillis())
            put("accounts", accounts)
            put("movements", movements)
        }
    }

    fun isDataEmpty(): Boolean =
        db.rawQuery("SELECT COUNT(*) FROM cuenta", null).use { it.moveToFirst() && it.getLong(0) == 0L }

    private fun listarCuentasParaRespaldo(): List<Cuenta> {
        val result = mutableListOf<Cuenta>()
        db.rawQuery("SELECT * FROM cuenta ORDER BY id", null).use { cursor ->
            while (cursor.moveToNext()) result.add(cuentaFrom(cursor))
        }
        return result
    }

    fun importSnapshot(payload: JSONObject): Boolean {
        val accounts = payload.optJSONArray("accounts") ?: return false
        val movements = payload.optJSONArray("movements") ?: JSONArray()
        val imageDir = File(appContext.filesDir, "account_images").apply { mkdirs() }
        return try {
            db.beginTransaction()
            db.delete("movimiento", null, null)
            db.delete("cuenta", null, null)
            for (i in 0 until accounts.length()) {
                val a = accounts.optJSONObject(i) ?: continue
                var imagePath: String? = null
                val base64 = a.optString("imagenBase64", "")
                if (base64.isNotBlank()) {
                    imagePath = File(imageDir, "account_${UUID.randomUUID()}.img").apply {
                        writeBytes(Base64.decode(base64, Base64.NO_WRAP))
                    }.absolutePath
                }
                val values = ContentValues().apply {
                    put("id", a.getLong("id"))
                    put("tipo", a.getString("tipo"))
                    put("nombre", a.getString("nombre"))
                    put("icono", a.getString("icono"))
                    put("color", a.optInt("color", 0))
                    put("direccion", if (a.isNull("direccion")) null else a.getString("direccion"))
                    put("imagen", imagePath)
                    put("meta_centavos", a.optLong("metaCentavos", 0))
                    put("fecha_meta", if (a.isNull("fechaMeta")) null else a.getLong("fechaMeta"))
                    put("usar_ingresos", if (a.optBoolean("usarIngresos")) 1 else 0)
                    put("creada_en", a.optLong("creadaEn", System.currentTimeMillis()))
                    put("archivada", if (a.optBoolean("archivada")) 1 else 0)
                }
                db.insertOrThrow("cuenta", null, values)
            }
            for (i in 0 until movements.length()) {
                val m = movements.optJSONObject(i) ?: continue
                val values = ContentValues().apply {
                    put("id", m.getLong("id"))
                    put("cuenta_id", m.getLong("cuentaId"))
                    put("id_externo", if (m.isNull("idExterno")) null else m.getString("idExterno"))
                    put("categoria", m.getString("categoria"))
                    put("subcategoria", if (m.isNull("subcategoria")) null else m.getString("subcategoria"))
                    put("concepto", m.getString("concepto"))
                    put("fecha", m.getLong("fecha"))
                    put("monto_centavos", m.getLong("montoCentavos"))
                    put("cantidad", if (m.isNull("cantidad")) null else m.getDouble("cantidad"))
                    put("unidad", if (m.isNull("unidad")) null else m.getString("unidad"))
                    put("nota", if (m.isNull("nota")) null else m.getString("nota"))
                    put("creado_en", m.optLong("creadoEn", System.currentTimeMillis()))
                    put("editado_en", if (m.isNull("editadoEn")) null else m.getLong("editadoEn"))
                    put("eliminado", 0)
                }
                db.insertOrThrow("movimiento", null, values)
            }
            db.execSQL("DELETE FROM sqlite_sequence WHERE name IN ('cuenta', 'movimiento')")
            db.execSQL("INSERT INTO sqlite_sequence(name, seq) SELECT 'cuenta', COALESCE(MAX(id), 0) FROM cuenta")
            db.execSQL("INSERT INTO sqlite_sequence(name, seq) SELECT 'movimiento', COALESCE(MAX(id), 0) FROM movimiento")
            db.setTransactionSuccessful()
            true
        } catch (_: Exception) {
            false
        } finally {
            db.endTransaction()
        }
    }

    fun renombrarSubcategoria(cuentaId: Long, anterior: String, nueva: String): Int {
        val values = ContentValues().apply { put("subcategoria", nueva) }
        return db.update(
            "movimiento",
            values,
            "cuenta_id = ? AND categoria IN (?, ?) AND subcategoria = ? COLLATE NOCASE",
            arrayOf(
                cuentaId.toString(),
                Categoria.GASTO.name,
                Categoria.GASTO_EXTRA.name,
                anterior
            )
        )
    }

    fun quitarSubcategoria(cuentaId: Long, subcategoria: String): Int {
        val values = ContentValues().apply { putNull("subcategoria") }
        return db.update(
            "movimiento",
            values,
            "cuenta_id = ? AND categoria IN (?, ?) AND subcategoria = ? COLLATE NOCASE",
            arrayOf(
                cuentaId.toString(),
                Categoria.GASTO.name,
                Categoria.GASTO_EXTRA.name,
                subcategoria
            )
        )
    }

}
