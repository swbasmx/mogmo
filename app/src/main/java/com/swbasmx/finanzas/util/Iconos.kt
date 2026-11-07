package com.swbasmx.finanzas.util

import com.swbasmx.finanzas.R

data class IconoItem(val key: String, val res: Int, val label: String)

object Iconos {
    val todos = listOf(
        IconoItem("pig", R.drawable.ic_pig, "Animales"),
        IconoItem("food", R.drawable.ic_food, "Alimento"),
        IconoItem("medicine", R.drawable.ic_medicine, "Salud"),
        IconoItem("debt", R.drawable.ic_debt, "Deuda"),
        IconoItem("money", R.drawable.ic_money, "Dinero"),
        IconoItem("sale", R.drawable.ic_sale, "Venta"),
        IconoItem("savings", R.drawable.ic_savings, "Ahorro"),
        IconoItem("home", R.drawable.ic_home, "Hogar"),
        IconoItem("car", R.drawable.ic_car, "Transporte"),
        IconoItem("tools", R.drawable.ic_tools, "Herramientas"),
        IconoItem("health", R.drawable.ic_health, "Bienestar"),
        IconoItem("wallet", R.drawable.ic_wallet, "Cartera"),
        IconoItem("other", R.drawable.ic_other, "Otro")
    )

    fun resFor(key: String?): Int =
        todos.firstOrNull { it.key == key }?.res ?: R.drawable.ic_other

    fun labelFor(key: String?): String =
        todos.firstOrNull { it.key == key }?.label ?: "Otro"
}
