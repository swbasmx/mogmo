package com.swbasmx.mogmo.util

import android.content.Context
import com.swbasmx.mogmo.R
import com.swbasmx.mogmo.model.Categoria
import com.swbasmx.mogmo.model.CuentaTipo
import com.swbasmx.mogmo.model.Direccion

class Labels(private val context: Context) {

    fun tipo(tipo: CuentaTipo): String = context.getString(
        when (tipo) {
            CuentaTipo.INVERSION -> R.string.investment
            CuentaTipo.DEUDA -> R.string.debt
            CuentaTipo.AHORRO -> R.string.savings_goal
        }
    )

    fun direccion(direccion: Direccion?): String = when (direccion) {
        Direccion.DEBO -> context.getString(R.string.i_owe)
        Direccion.ME_DEBEN -> context.getString(R.string.they_owe_me)
        null -> ""
    }

    fun categoria(categoria: Categoria): String = context.getString(
        when (categoria) {
            Categoria.INVERSION -> R.string.total_investment
            Categoria.GASTO -> R.string.expenses
            Categoria.GASTO_EXTRA -> R.string.extra_expenses
            Categoria.INGRESO -> R.string.incomes
            Categoria.CARGO -> R.string.charge
            Categoria.ABONO -> R.string.payment
            Categoria.APORTE -> R.string.savings_contribution
            Categoria.RETIRO -> R.string.savings_withdrawal
        }
    )

    fun categoriaCorta(categoria: Categoria): String = context.getString(
        when (categoria) {
            Categoria.INVERSION -> R.string.investment
            Categoria.GASTO -> R.string.expense
            Categoria.GASTO_EXTRA -> R.string.extra
            Categoria.INGRESO -> R.string.income
            Categoria.CARGO -> R.string.charge
            Categoria.ABONO -> R.string.payment
            Categoria.APORTE -> R.string.contribution
            Categoria.RETIRO -> R.string.withdrawal
        }
    )
}
