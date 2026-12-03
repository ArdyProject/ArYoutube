package com.ardyproject.aryoutube

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class SpectrumLoadingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val barCount = 24
    private var phase = 0f
    private val rect = RectF()

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val animator = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
        duration = 1100L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.RESTART
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            barPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    Color.parseColor("#FF2E54"),
                    Color.parseColor("#FF6B3D"),
                    Color.parseColor("#00E5FF")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val totalSpacing = w * 0.42f
        val spacing = totalSpacing / (barCount - 1)
        val barWidth = (w - totalSpacing) / barCount
        val centerY = h / 2f

        for (i in 0 until barCount) {
            val wave1 = sin(phase + i * 0.42f)
            val wave2 = cos(phase * 1.5f - i * 0.28f)
            val envelope = sin((i.toFloat() / (barCount - 1)) * Math.PI).toFloat().coerceAtLeast(0.25f)
            val normalized = (abs(wave1 * 0.65f + wave2 * 0.35f) * envelope).coerceIn(0.14f, 1.0f)

            val barHeight = h * normalized
            val left = i * (barWidth + spacing)
            val top = centerY - barHeight / 2f
            val bottom = centerY + barHeight / 2f

            rect.set(left, top, left + barWidth, bottom)
            canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, barPaint)
        }
    }
}
