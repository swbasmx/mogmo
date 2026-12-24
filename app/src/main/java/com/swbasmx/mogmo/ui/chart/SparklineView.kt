package com.swbasmx.mogmo.ui.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR

class SparklineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var values: List<Float> = emptyList()

    fun setValues(data: List<Long>) {
        values = data.map { it.toFloat() }
        contentDescription = if (values.isEmpty()) null else {
            context.getString(com.swbasmx.mogmo.R.string.sparkline_description)
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        line.color = MaterialColors.getColor(this, MaterialR.attr.colorPrimary)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.size < 2 || width <= 0 || height <= 0) return
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 0f
        val span = (max - min).coerceAtLeast(1f)
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = width * index / (values.size - 1).toFloat()
            val y = height - ((value - min) / span) * (height * 0.82f) - height * 0.09f
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, line)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
