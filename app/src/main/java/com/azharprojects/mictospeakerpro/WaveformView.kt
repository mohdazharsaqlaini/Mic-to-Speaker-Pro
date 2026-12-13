package com.azharprojects.mictospeakerpro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.sin

class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val barCount = 19
    private val barLevels = FloatArray(barCount) { 0.08f }
    private var phase = 0f

    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.orange_primary)
        style = Paint.Style.FILL
    }

    private val idlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.card_stroke)
        style = Paint.Style.FILL
    }

    private val rect = RectF()

    fun updateAmplitude(level: Float) {
        phase += 0.45f
        val center = barCount / 2f
        for (i in 0 until barCount) {
            val distFromCenter = kotlin.math.abs(i - center) / center
            val envelope = 1.0f - (distFromCenter * 0.55f)
            val wave = 0.75f + 0.25f * sin(phase + i * 0.7f)
            val target = (0.08f + level * envelope * wave * 1.15f).coerceIn(0.08f, 1.0f)
            barLevels[i] = barLevels[i] * 0.55f + target * 0.45f
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val totalSlotWidth = width.toFloat() / barCount
        val barWidth = (totalSlotWidth * 0.48f).coerceAtLeast(6f)
        val radius = barWidth / 2f
        val midY = height / 2f

        for (i in 0 until barCount) {
            val barHeight = (height * barLevels[i]).coerceAtLeast(barWidth)
            val left = i * totalSlotWidth + (totalSlotWidth - barWidth) / 2f
            val top = midY - barHeight / 2f
            rect.set(left, top, left + barWidth, top + barHeight)

            val paint = if (barLevels[i] > 0.14f) activePaint else idlePaint
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
