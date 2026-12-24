package com.swbasmx.mogmo.model

data class Resumen(
    val inversionTotal: Long = 0,
    val gastos: Long = 0,
    val gastosExtra: Long = 0,
    val ingresos: Long = 0,
    val cargos: Long = 0,
    val abonos: Long = 0,
    val aportes: Long = 0,
    val retiros: Long = 0
) {
    val costoTotal: Long get() = inversionTotal + gastos + gastosExtra
    val utilidad: Long get() = ingresos - costoTotal
    val roi: Double get() = if (costoTotal > 0) utilidad.toDouble() / costoTotal * 100.0 else 0.0
    val recuperado: Double get() = if (costoTotal > 0) ingresos.toDouble() / costoTotal * 100.0 else 0.0
    val saldoDeuda: Long get() = cargos - abonos
    val porcentajePagado: Double get() = if (cargos > 0) abonos.toDouble() / cargos * 100.0 else 0.0
    val ahorrado: Long get() = aportes - retiros
}

data class TotalesGlobales(
    val deuda: Long = 0,
    val porCobrar: Long = 0,
    val invertido: Long = 0,
    val utilidad: Long = 0,
    val ahorrado: Long = 0
) {
    val patrimonio: Long get() = invertido + ahorrado + porCobrar - deuda
}

data class DuracionCiclo(
    val fechaCompra: Long,
    val dias: Long,
    val enCurso: Boolean
)

data class DuracionSubcategoria(
    val subcategoria: String,
    val ciclos: List<DuracionCiclo>
) {
    val cerrados: List<DuracionCiclo> get() = ciclos.filter { !it.enCurso }
    val promedioCerrados: Double get() = if (cerrados.isEmpty()) 0.0 else cerrados.sumOf { it.dias }.toDouble() / cerrados.size
    val enCurso: DuracionCiclo? get() = ciclos.firstOrNull { it.enCurso }
}
