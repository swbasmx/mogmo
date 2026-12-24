package com.swbasmx.mogmo.model

data class ImportRow(
    val idExterno: String?,
    val categoria: Categoria,
    val subcategoria: String?,
    val concepto: String,
    val fecha: Long,
    val montoCentavos: Long,
    val cantidad: Double?,
    val unidad: String?,
    val nota: String?
)

data class ImportAccountGroup(
    val nombre: String,
    val tipo: CuentaTipo,
    val icono: String,
    val direccion: Direccion?,
    val rows: List<ImportRow>,
    val metaCentavos: Long = 0,
    val fechaMeta: Long? = null
)

data class ImportPreview(
    val groups: List<ImportAccountGroup>,
    val errors: List<String>
) {
    val totalMovimientos: Int get() = groups.sumOf { it.rows.size }
    val totalCuentas: Int get() = groups.size
}

data class ImportResult(
    val cuentasCreadas: Int,
    val movimientosInsertados: Int,
    val movimientosOmitidos: Int
)
