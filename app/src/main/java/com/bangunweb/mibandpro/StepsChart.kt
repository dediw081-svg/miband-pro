package com.bangunweb.mibandpro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class StepsChart @JvmOverloads constructor(
    private val ctx: Context, attrs: AttributeSet? = null
) : View(ctx, attrs) {

    private var data: List<HealthRepo.DaySteps> = emptyList()
    private var goal = 8000

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ctx.getColor(R.color.primary)
    }
    private val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ctx.getColor(R.color.accent)
        strokeWidth = ctx.dp(2).toFloat()
        style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ctx.getColor(R.color.text_secondary)
        textSize = ctx.dp(11).toFloat()
        textAlign = Paint.Align.CENTER
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ctx.getColor(R.color.text_primary)
        textSize = ctx.dp(10).toFloat()
        textAlign = Paint.Align.CENTER
    }

    fun setData(list: List<HealthRepo.DaySteps>, goalSteps: Int) {
        data = list
        goal = goalSteps
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = resolveSize(ctx.dp(180), heightMeasureSpec)
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (data.isEmpty()) {
            canvas.drawText("Belum ada data langkah", w / 2, h / 2, textPaint)
            return
        }
        val bottomPad = ctx.dp(22).toFloat()
        val topPad = ctx.dp(18).toFloat()
        val chartH = h - bottomPad - topPad
        val maxVal = maxOf(data.maxOfOrNull { it.steps } ?: 0L, goal.toLong(), 1L).toFloat()
        val slot = w / data.size
        val barW = slot * 0.5f
        val r = ctx.dp(5).toFloat()

        // goal line
        val goalY = topPad + chartH * (1f - goal / maxVal)
        canvas.drawLine(0f, goalY, w, goalY, goalPaint)

        data.forEachIndexed { i, d ->
            val cx = slot * i + slot / 2
            val bh = chartH * (d.steps / maxVal)
            val left = cx - barW / 2
            val top = topPad + chartH - bh
            val rect = RectF(left, top, left + barW, topPad + chartH)
            barPaint.color = if (d.steps >= goal) ctx.getColor(R.color.accent) else ctx.getColor(R.color.primary)
            canvas.drawRoundRect(rect, r, r, barPaint)
            if (d.steps > 0) {
                canvas.drawText((d.steps / 1000f).let { String.format("%.1fk", it) }, cx, maxOf(top - ctx.dp(4), ctx.dp(11).toFloat()), valuePaint)
            }
            canvas.drawText(d.label, cx, h - ctx.dp(5), textPaint)
        }
    }
}
