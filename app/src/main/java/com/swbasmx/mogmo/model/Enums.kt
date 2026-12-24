package com.swbasmx.mogmo.model

enum class CuentaTipo {
    INVERSION,
    DEUDA,
    AHORRO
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
    ABONO,
    APORTE,
    RETIRO;

    val esIngreso: Boolean get() = this == INGRESO
    val esDeuda: Boolean get() = this == CARGO || this == ABONO
    val esAhorro: Boolean get() = this == APORTE || this == RETIRO

    companion object {
        fun deNombre(valor: String): Categoria? =
            entries.firstOrNull { it.name.equals(valor.trim(), ignoreCase = true) }

        fun paraTipo(tipo: CuentaTipo): List<Categoria> = when (tipo) {
            CuentaTipo.INVERSION -> listOf(INVERSION, GASTO, GASTO_EXTRA, INGRESO)
            CuentaTipo.DEUDA -> listOf(CARGO, ABONO)
            CuentaTipo.AHORRO -> listOf(APORTE, RETIRO)
        }
    }
}
