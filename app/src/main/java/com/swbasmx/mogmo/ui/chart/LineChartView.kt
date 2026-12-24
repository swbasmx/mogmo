package com.swbasmx.mogmo.ui.chart

import com.swbasmx.mogmo.R

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.swbasmx.mogmo.util.Money

class LineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = sp(2.2f)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = sp(0.7f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9f)
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(8f)
        textAlign = Paint.Align.LEFT
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private var points: List<ChartPoint> = emptyList()
    private var reveal = 1f
    private var animator: ValueAnimator? = null
    var valueFormatter: (Long) -> String = { Money.format(it) }

    private fun applyColors() {
        val primary = ChartTheme.primary(this)
        linePaint.color = primary
        pointPaint.color = primary
        gridPaint.color = ColorUtils.setAlphaComponent(ChartTheme.outline(this), 70)
        labelPaint.color = ChartTheme.onSurfaceVariant(this)
        valuePaint.color = ChartTheme.onSurface(this)
        emptyPaint.color = ChartTheme.onSurfaceVariant(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyColors()
    }

    fun setData(data: List<ChartPoint>) {
        points = data
        animator?.cancel()
        contentDescription = data.joinToString(", ") { "${it.label}: ${valueFormatter(it.value)}" }
        if (data.isEmpty() || !ValueAnimator.areAnimatorsEnabled()) {
            reveal = 1f
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 600L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                reveal = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        if (points.isEmpty()) {
            canvas.drawText(resources.getString(R.string.no_data), width / 2f, height / 2f, emptyPaint)
            return
        }

        linePaint.alpha = (255 * reveal).toInt()
        fillPaint.alpha = (255 * reveal).toInt()
        pointPaint.alpha = (255 * reveal).toInt()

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
            gridPaint.color = ColorUtils.setAlphaComponent(ChartTheme.outline(this), 140)
            canvas.drawLine(left, zeroY, right, zeroY, gridPaint)
            gridPaint.color = ColorUtils.setAlphaComponent(ChartTheme.outline(this), 70)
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

        val primary = ChartTheme.primary(this)
        fillPaint.shader = LinearGradient(
            0f, top, 0f, bottom,
            ColorUtils.setAlphaComponent(primary, 0x55),
            ColorUtils.setAlphaComponent(primary, 0x05),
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

        valuePaint.color = ChartTheme.onSurface(this)
        canvas.drawText(valueFormatter(maxValue), left, top - sp(2f), valuePaint)
        if (minValue < 0) {
            valuePaint.textAlign = Paint.Align.LEFT
            canvas.drawText(valueFormatter(minValue), left, bottom - sp(3f), valuePaint)
        }
    }

    private fun sp(value: Float): Float = value * resources.displayMetrics.scaledDensity
}
