package com.swbasmx.mogmo.ui.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR

class StackedBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var segments: List<Pair<Long, Int>> = emptyList()

    fun setSegments(values: List<Pair<Long, Int>>) {
        segments = values.filter { it.first > 0 }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        val radius = h / 2f
        paint.color = MaterialColors.getColor(
            this,
            MaterialR.attr.colorSurfaceVariant,
            0xFFEEF2F0.toInt()
        )
        canvas.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, paint)
        val total = segments.sumOf { it.first }
        if (total <= 0L) return
        val gap = 2f
        var x = 0f
        segments.forEachIndexed { index, (value, color) ->
            val segmentWidth = (w * value.toFloat() / total.toFloat())
            val right = if (index == segments.lastIndex) w else x + segmentWidth
            paint.color = color
            canvas.drawRoundRect(RectF(x, 0f, right, h), radius, radius, paint)
            x = right + gap
        }
    }
}
