package com.swbasmx.mogmo.ui.chart

import android.graphics.Color
import android.view.View
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR

object ChartTheme {
    var forceLight = false

    private fun color(view: View, attr: Int, fallback: Int): Int =
        if (forceLight) fallback else MaterialColors.getColor(view, attr, fallback)

    fun onSurface(view: View): Int = color(view, MaterialR.attr.colorOnSurface, 0xFF14342B.toInt())
    fun onSurfaceVariant(view: View): Int = color(view, MaterialR.attr.colorOnSurfaceVariant, 0xFF52796F.toInt())
    fun outline(view: View): Int = color(view, MaterialR.attr.colorOutline, 0xFF8FA99A.toInt())
    fun primary(view: View): Int = color(view, MaterialR.attr.colorPrimary, 0xFF4356B4.toInt())
    fun secondary(view: View): Int = color(view, MaterialR.attr.colorSecondary, 0xFF52796F.toInt())
    fun tertiary(view: View): Int = color(view, MaterialR.attr.colorTertiary, 0xFF8292D6.toInt())
    fun surfaceVariant(view: View): Int = color(view, MaterialR.attr.colorSurfaceVariant, 0xFFEAF4EE.toInt())
}
