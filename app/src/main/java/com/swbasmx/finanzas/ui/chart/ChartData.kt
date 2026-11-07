package com.swbasmx.finanzas.ui.chart

data class ChartSlice(
    val label: String,
    val value: Long,
    val color: Int
)

data class ChartBar(
    val label: String,
    val value: Long,
    val color: Int? = null
)

data class ChartPoint(
    val label: String,
    val value: Long
)
