package com.swbasmx.finanzas.ui.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.swbasmx.finanzas.util.Money

class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E3EFE7")
        strokeWidth = sp(0.7f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#52796F")
        textSize = sp(9f)
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#14342B")
        textSize = sp(8f)
        textAlign = Paint.Align.CENTER
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8FA99A")
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private var bars: List<ChartBar> = emptyList()
    var valueFormatter: (Long) -> String = { Money.format(it) }

    fun setData(data: List<ChartBar>) {
        bars = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val left = sp(8f)
        val right = width - sp(8f)
        val top = sp(18f)
        val bottom = height - sp(22f)
        val usableHeight = bottom - top
        val usableWidth = right - left

        if (bars.isEmpty() || bars.all { it.value == 0L }) {
            canvas.drawText("Sin datos", width / 2f, height / 2f, emptyPaint)
            return
        }

        val max = bars.maxOf { it.value }.coerceAtLeast(1L)
        val count = bars.size
        val gap = usableWidth / (count * 5f)
        val slot = usableWidth / count
        val barWidth = (slot - gap * 2f).coerceAtLeast(sp(8f))

        // Grid (3 lines)
        for (i in 1..3) {
            val y = bottom - usableHeight * (i / 3f)
            canvas.drawLine(left, y, right, y, gridPaint)
        }

        bars.forEachIndexed { index, bar ->
            val centerX = left + slot * index + slot / 2f
            val barHeight = usableHeight * (bar.value.toFloat() / max.toFloat())
            val rect = RectF(
                centerX - barWidth / 2f,
                bottom - barHeight,
                centerX + barWidth / 2f,
                bottom
            )
            barPaint.color = bar.color ?: Color.parseColor("#2D6A4F")
            val radius = minOf(sp(5f), barWidth / 2f, barHeight / 2f)
            canvas.drawRoundRect(rect, radius, radius, barPaint)

            if (barHeight > sp(16f)) {
                valuePaint.color = Color.parseColor("#14342B")
                canvas.drawText(
                    valueFormatter(bar.value),
                    centerX,
                    bottom - barHeight - sp(3f),
                    valuePaint
                )
            }
            labelPaint.textSize = sp(9f)
            canvas.drawText(shortLabel(bar.label), centerX, bottom + sp(13f), labelPaint)
        }
    }

    private fun shortLabel(label: String): String =
        if (label.length <= 6) label else label.take(5) + "…"

    private fun sp(value: Float): Float = value * resources.displayMetrics.scaledDensity
}
