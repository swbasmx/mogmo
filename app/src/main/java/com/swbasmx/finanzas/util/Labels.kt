package com.swbasmx.finanzas.util

import com.swbasmx.finanzas.model.Categoria
import com.swbasmx.finanzas.model.CuentaTipo
import com.swbasmx.finanzas.model.Direccion

object Labels {
    fun tipo(tipo: CuentaTipo): String = when (tipo) {
        CuentaTipo.INVERSION -> "Inversión"
        CuentaTipo.DEUDA -> "Deuda"
    }

    fun direccion(direccion: Direccion?): String = when (direccion) {
        Direccion.DEBO -> "Debo"
        Direccion.ME_DEBEN -> "Me deben"
        null -> ""
    }

    fun categoria(categoria: Categoria): String = when (categoria) {
        Categoria.INVERSION -> "Inversión total"
        Categoria.GASTO -> "Gastos"
        Categoria.GASTO_EXTRA -> "Gastos extra"
        Categoria.INGRESO -> "Ingresos"
        Categoria.CARGO -> "Cargo"
        Categoria.ABONO -> "Abono"
    }

    fun categoriaCorta(categoria: Categoria): String = when (categoria) {
        Categoria.INVERSION -> "Inversión"
        Categoria.GASTO -> "Gasto"
        Categoria.GASTO_EXTRA -> "Extra"
        Categoria.INGRESO -> "Ingreso"
        Categoria.CARGO -> "Cargo"
        Categoria.ABONO -> "Abono"
    }
}
