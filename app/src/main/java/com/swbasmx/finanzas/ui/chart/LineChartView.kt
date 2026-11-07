package com.swbasmx.finanzas.ui.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.swbasmx.finanzas.util.Money

class LineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2D6A4F")
        strokeWidth = sp(2.2f)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2D6A4F")
        style = Paint.Style.FILL
    }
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
        textAlign = Paint.Align.LEFT
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8FA99A")
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private var points: List<ChartPoint> = emptyList()
    var valueFormatter: (Long) -> String = { Money.format(it) }

    fun setData(data: List<ChartPoint>) {
        points = data
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        if (points.isEmpty()) {
            canvas.drawText("Sin datos", width / 2f, height / 2f, emptyPaint)
            return
        }

        val left = sp(8f)
        val right = width - sp(8f)
        val top = sp(14f)
        val bottom = height - sp(22f)
        val usableWidth = right - left
        val usableHeight = bottom - top

        val values = points.map { it.value }
        val maxValue = maxOf(values.maxOrNull() ?: 0L, 0L)
        val minValue = minOf(values.minOrNull() ?: 0L, 0L)
        val range = (maxValue - minValue).coerceAtLeast(1L)

        for (i in 1..3) {
            val y = bottom - usableHeight * (i / 3f)
            canvas.drawLine(left, y, right, y, gridPaint)
        }

        val zeroY = bottom - usableHeight * ((0L - minValue).toFloat() / range.toFloat())
        if (minValue < 0 && maxValue > 0) {
            gridPaint.color = Color.parseColor("#C9DED2")
            canvas.drawLine(left, zeroY, right, zeroY, gridPaint)
            gridPaint.color = Color.parseColor("#E3EFE7")
        }

        val stepX = if (points.size == 1) 0f else usableWidth / (points.size - 1).toFloat()
        val path = Path()
        val fillPath = Path()
        val coords = mutableListOf<Pair<Float, Float>>()
        points.forEachIndexed { index, point ->
            val x = left + stepX * index
            val y = bottom - usableHeight * ((point.value - minValue).toFloat() / range.toFloat())
            coords.add(x to y)
            if (index == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, bottom)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(coords.last().first, bottom)
        fillPath.close()

        fillPaint.shader = LinearGradient(
            0f, top, 0f, bottom,
            Color.parseColor("#552D6A4F"),
            Color.parseColor("#052D6A4F"),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(path, linePaint)

        coords.forEach { (x, y) ->
            canvas.drawCircle(x, y, sp(2.6f), pointPaint)
        }

        // Etiquetas: primera, última y algunas intermedias.
        val labelIndices = when {
            points.size <= 4 -> points.indices.toList()
            else -> listOf(0, points.size / 2, points.size - 1).distinct()
        }
        for (index in labelIndices) {
            val point = points[index]
            val x = left + stepX * index
            canvas.drawText(point.label, x, bottom + sp(13f), labelPaint)
        }

        valuePaint.color = Color.parseColor("#14342B")
        canvas.drawText(valueFormatter(maxValue), left, top - sp(2f), valuePaint)
        if (minValue < 0) {
            valuePaint.textAlign = Paint.Align.LEFT
            canvas.drawText(valueFormatter(minValue), left, bottom - sp(3f), valuePaint)
        }
    }

    private fun sp(value: Float): Float = value * resources.displayMetrics.scaledDensity
}
