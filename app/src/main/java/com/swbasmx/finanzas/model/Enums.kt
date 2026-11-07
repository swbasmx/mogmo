package com.swbasmx.finanzas.model

enum class CuentaTipo {
    INVERSION,
    DEUDA
}

enum class Direccion {
    DEBO,
    ME_DEBEN
}

enum class Categoria {
    INVERSION,
    GASTO,
    GASTO_EXTRA,
    INGRESO,
    CARGO,
    ABONO;

    val esIngreso: Boolean get() = this == INGRESO
    val esDeuda: Boolean get() = this == CARGO || this == ABONO

    companion object {
        fun deNombre(valor: String): Categoria? =
            entries.firstOrNull { it.name.equals(valor.trim(), ignoreCase = true) }

        fun paraTipo(tipo: CuentaTipo): List<Categoria> = when (tipo) {
            CuentaTipo.INVERSION -> listOf(INVERSION, GASTO, GASTO_EXTRA, INGRESO)
            CuentaTipo.DEUDA -> listOf(CARGO, ABONO)
        }
    }
}
