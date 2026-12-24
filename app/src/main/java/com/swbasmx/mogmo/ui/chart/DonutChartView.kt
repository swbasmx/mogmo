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

class DonutChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
        textAlign = Paint.Align.RIGHT
    }
    private val legendDotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var slices: List<ChartSlice> = emptyList()
    private var reveal = 1f
    private var animator: ValueAnimator? = null

    private fun applyColors() {
        textPaint.color = ChartTheme.onSurface(this)
        labelPaint.color = ChartTheme.onSurfaceVariant(this)
        valuePaint.color = ChartTheme.onSurface(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyColors()
    }

    fun setData(data: List<ChartSlice>) {
        slices = data.filter { it.value > 0 }
        animator?.cancel()
        contentDescription = slices.joinToString(", ") { "${it.label}: ${Money.format(it.value)}" }
        if (slices.isEmpty() || !ValueAnimator.areAnimatorsEnabled()) {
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

        val total = slices.sumOf { it.value }
        val legendWidth = width * 0.42f
        val donutSize = minOf(width - legendWidth, height.toFloat())
        val left = (width - legendWidth - donutSize) / 2f
        val top = (height - donutSize) / 2f
        val size = donutSize * 0.78f
        val cx = left + donutSize / 2f
        val cy = top + donutSize / 2f
        val stroke = size * 0.22f
        val oval = RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)
        ringPaint.strokeWidth = stroke

        if (total <= 0) {
            ringPaint.color = ChartTheme.surfaceVariant(this)
            canvas.drawArc(oval, 0f, 360f, false, ringPaint)
            textPaint.textSize = sp(11f)
            textPaint.color = ChartTheme.onSurfaceVariant(this)
            canvas.drawText(resources.getString(R.string.no_data), cx, cy + sp(4f), textPaint)
            return
        }

        var start = -90f
        for (slice in slices) {
            val sweep = slice.value.toFloat() / total.toFloat() * 360f
            ringPaint.color = slice.color
            canvas.drawArc(oval, start, (sweep - 1.2f) * reveal, false, ringPaint)
            start += sweep
        }

        textPaint.textSize = sp(9f)
        textPaint.color = ChartTheme.onSurfaceVariant(this)
        canvas.drawText("TOTAL", cx, cy - sp(6f), textPaint)
        textPaint.textSize = sp(13f)
        textPaint.color = ChartTheme.onSurface(this)
        canvas.drawText(Money.format(total), cx, cy + sp(10f), textPaint)

        var y = top + sp(14f)
        val legendLeft = width - legendWidth + sp(4f)
        val dotRadius = sp(3.5f)
        val lineHeight = sp(19f)
        for (slice in slices) {
            if (y > height - sp(4f)) break
            legendDotPaint.color = slice.color
            canvas.drawCircle(legendLeft + dotRadius, y - sp(3.5f), dotRadius, legendDotPaint)
            labelPaint.color = ChartTheme.onSurfaceVariant(this)
            labelPaint.textSize = sp(10f)
            canvas.drawText(slice.label, legendLeft + dotRadius * 2 + sp(6f), y, labelPaint)
            valuePaint.color = ChartTheme.onSurface(this)
            valuePaint.textSize = sp(10f)
            canvas.drawText(Money.format(slice.value), width.toFloat() - sp(4f), y, valuePaint)
            y += lineHeight
        }
    }

    private fun sp(value: Float): Float = value * resources.displayMetrics.scaledDensity
}
