package com.swbasmx.mogmo.ui.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.animation.ValueAnimator
import android.util.AttributeSet
import android.view.animation.DecelerateInterpolator
import android.view.View
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MaterialR

class ProgressRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    private var progress = 0f
    private var centerText = ""
    private var labelText = ""

    init {
        applyThemeColors()
    }

    private fun applyThemeColors() {
        val primary = MaterialColors.getColor(this, MaterialR.attr.colorPrimary, Color.parseColor("#2D6A4F"))
        val track = MaterialColors.getColor(this, MaterialR.attr.colorOutline, Color.parseColor("#8FA99A"))
        val text = MaterialColors.getColor(this, MaterialR.attr.colorOnSurface, Color.parseColor("#14342B"))
        val muted = MaterialColors.getColor(this, MaterialR.attr.colorOnSurfaceVariant, Color.parseColor("#52796F"))
        setColors(primary, track, text, muted)
    }

    fun setColors(ring: Int, track: Int, text: Int, label: Int) {
        ringPaint.color = ring
        trackPaint.color = androidx.core.graphics.ColorUtils.setAlphaComponent(track, 90)
        valuePaint.color = text
        labelPaint.color = label
        invalidate()
    }

    fun setData(progress: Float, centerText: String, labelText: String) {
        this.progress = progress.coerceIn(0f, 100f)
        this.centerText = centerText
        this.labelText = labelText
        invalidate()
    }

    fun animateTo(progress: Float, label: String, duration: Long = 650L) {
        val target = progress.coerceIn(0f, 100f)
        this.labelText = label
        ValueAnimator.ofFloat(0f, target).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                this@ProgressRingView.progress = it.animatedValue as Float
                this@ProgressRingView.centerText = "${this@ProgressRingView.progress.toInt()}%"
                this@ProgressRingView.invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return
        val stroke = size * 0.06f
        val padding = stroke / 2f + size * 0.04f
        val oval = RectF(padding, padding, size - padding, size - padding)
        ringPaint.strokeWidth = stroke
        trackPaint.strokeWidth = stroke
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        canvas.drawArc(oval, -90f, 360f * progress / 100f, false, ringPaint)

        valuePaint.textSize = size * 0.18f
        labelPaint.textSize = size * 0.10f
        val centerX = size / 2f
        val centerY = size / 2f
        canvas.drawText(centerText, centerX, centerY + size * 0.02f, valuePaint)
        if (labelText.isNotBlank()) {
            canvas.drawText(labelText, centerX, centerY + size * 0.17f, labelPaint)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyThemeColors()
    }
}
