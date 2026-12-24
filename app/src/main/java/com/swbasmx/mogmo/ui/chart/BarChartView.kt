package com.swbasmx.mogmo.ui.chart

import com.swbasmx.mogmo.R

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.swbasmx.mogmo.util.Money

class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = sp(0.7f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9f)
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(8f)
        textAlign = Paint.Align.CENTER
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private var bars: List<ChartBar> = emptyList()
    private var reveal = 1f
    private var animator: ValueAnimator? = null
    var valueFormatter: (Long) -> String = { Money.format(it) }

    private fun applyColors() {
        gridPaint.color = androidx.core.graphics.ColorUtils.setAlphaComponent(
            ChartTheme.outline(this),
            70
        )
        labelPaint.color = ChartTheme.onSurfaceVariant(this)
        valuePaint.color = ChartTheme.onSurface(this)
        emptyPaint.color = ChartTheme.onSurfaceVariant(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyColors()
    }

    fun setData(data: List<ChartBar>) {
        bars = data
        animator?.cancel()
        contentDescription = data.joinToString(", ") { "${it.label}: ${valueFormatter(it.value)}" }
        if (data.isEmpty() || !ValueAnimator.areAnimatorsEnabled()) {
            reveal = 1f
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 550L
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

        val left = sp(8f)
        val right = width - sp(8f)
        val top = sp(18f)
        val bottom = height - sp(22f)
        val usableHeight = bottom - top
        val usableWidth = right - left

        if (bars.isEmpty() || bars.all { it.value == 0L }) {
            canvas.drawText(resources.getString(R.string.no_data), width / 2f, height / 2f, emptyPaint)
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
            val barHeight = usableHeight * (bar.value.toFloat() / max.toFloat()) * reveal
            val rect = RectF(
                centerX - barWidth / 2f,
                bottom - barHeight,
                centerX + barWidth / 2f,
                bottom
            )
            barPaint.color = bar.color ?: ChartTheme.primary(this)
            val radius = minOf(sp(5f), barWidth / 2f, barHeight / 2f)
            canvas.drawRoundRect(rect, radius, radius, barPaint)

            if (barHeight > sp(16f)) {
                valuePaint.color = ChartTheme.onSurface(this)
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
