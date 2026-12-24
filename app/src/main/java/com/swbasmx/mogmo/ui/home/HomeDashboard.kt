package com.swbasmx.mogmo.ui.home

import com.swbasmx.mogmo.model.TotalesGlobales
import com.swbasmx.mogmo.ui.chart.ChartBar

data class HomeDashboard(
    val totales: TotalesGlobales,
    val count: Int,
    val monthlyBars: List<ChartBar>
)
