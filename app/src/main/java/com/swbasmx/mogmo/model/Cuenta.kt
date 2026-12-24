package com.swbasmx.mogmo.model

data class Cuenta(
    val id: Long = 0,
    val tipo: CuentaTipo,
    val nombre: String,
    val icono: String,
    val color: Int = 0,
    val direccion: Direccion? = null,
    val imagen: String? = null,
    val metaCentavos: Long = 0,
    val fechaMeta: Long? = null,
    val usarIngresos: Boolean = false,
    val creadaEn: Long = System.currentTimeMillis(),
    val archivada: Boolean = false
)

data class Movimiento(
    val id: Long = 0,
    val cuentaId: Long,
    val idExterno: String? = null,
    val categoria: Categoria,
    val subcategoria: String? = null,
    val concepto: String,
    val fecha: Long,
    val montoCentavos: Long,
    val cantidad: Double? = null,
    val unidad: String? = null,
    val nota: String? = null,
    val creadoEn: Long = System.currentTimeMillis(),
    val editadoEn: Long? = null,
    val eliminado: Boolean = false
)
