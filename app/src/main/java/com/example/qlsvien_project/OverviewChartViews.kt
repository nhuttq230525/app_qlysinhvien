package com.example.qlsvien_project

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class RoomDonutChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var occupiedCount = 90
    private var vacantCount = 22
    private var maintenanceCount = 8

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#CBD5E1")
    }

    private val occupiedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#1D63ED")
    }

    private val maintenancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        color = Color.parseColor("#EF4444")
    }

    private val percentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textAlign = Paint.Align.CENTER
    }

    private val arcRect = RectF()

    fun setRoomStats(occupied: Int, vacant: Int, maintenance: Int) {
        occupiedCount = occupied.coerceAtLeast(0)
        vacantCount = vacant.coerceAtLeast(0)
        maintenanceCount = maintenance.coerceAtLeast(0)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val strokeWidth = 13f * density
        val padding = strokeWidth / 2f + 4f * density

        val size = minOf(width, height).toFloat()
        val left = (width - size) / 2f + padding
        val top = (height - size) / 2f + padding
        val right = (width + size) / 2f - padding
        val bottom = (height + size) / 2f - padding

        arcRect.set(left, top, right, bottom)
        trackPaint.strokeWidth = strokeWidth
        occupiedPaint.strokeWidth = strokeWidth
        maintenancePaint.strokeWidth = strokeWidth

        val total = (occupiedCount + vacantCount + maintenanceCount).coerceAtLeast(1)
        val occupiedRatio = occupiedCount.toFloat() / total
        val maintenanceRatio = maintenanceCount.toFloat() / total

        val occupiedSweep = 360f * occupiedRatio
        val maintenanceSweep = 360f * maintenanceRatio

        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)
        canvas.drawArc(arcRect, -90f, occupiedSweep, false, occupiedPaint)
        if (maintenanceSweep > 0.5f) {
            canvas.drawArc(arcRect, -90f + occupiedSweep, maintenanceSweep, false, maintenancePaint)
        }

        val percentText = "${(occupiedRatio * 100).toInt()}%"
        percentPaint.textSize = 18f * density
        labelPaint.textSize = 11f * density

        val centerY = height / 2f
        canvas.drawText(percentText, width / 2f, centerY - 1f * density, percentPaint)
        canvas.drawText("có người ở", width / 2f, centerY + 13f * density, labelPaint)
    }
}

class MonthlyRevenueBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val months = listOf("T6", "T7", "T8", "T9", "T10", "T11")
    private var values = listOf(0f, 0f, 0f, 0f, 0f, 0f)
    private val baseMaxValue = 450f

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EEF2F6")
        strokeWidth = 2f
    }

    private val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
    }

    private val inactiveBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E8EFFD")
        style = Paint.Style.FILL
    }

    private val activeBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D63ED")
        style = Paint.Style.FILL
    }

    private val barRect = RectF()

    fun setMonthlyValues(newValues: List<Float>) {
        if (newValues.size == months.size) {
            values = newValues.map { it.coerceAtLeast(0f) }
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        axisTextPaint.textSize = 10f * d
        gridPaint.strokeWidth = 1f * d

        val leftAxisWidth = 28f * d
        val bottomLabelHeight = 20f * d
        val topPadding = 8f * d
        val chartBottom = height - bottomLabelHeight
        val chartHeight = (chartBottom - topPadding).coerceAtLeast(1f)

        val dataMax = values.maxOrNull() ?: 0f
        val effectiveMax = if (dataMax > 10f) maxOf(baseMaxValue, dataMax * 1.15f) else 10f

        // Đường kẻ ngang 0, 200, 400
        listOf(0f, 200f, 400f).forEach { level ->
            val y = chartBottom - (level / baseMaxValue).coerceIn(0f, 1f) * chartHeight
            canvas.drawLine(leftAxisWidth, y, width.toFloat(), y, gridPaint)
            val text = if (level == 0f) "0" else level.toInt().toString()
            canvas.drawText(text, 0f, y + 3.5f * d, axisTextPaint)
        }
        canvas.drawText("Tr đ", 0f, height - 3f * d, axisTextPaint)

        val chartWidth = (width - leftAxisWidth - 6f * d).coerceAtLeast(1f)
        val slotWidth = chartWidth / months.size
        val barWidth = (slotWidth * 0.62f).coerceAtMost(42f * d)

        months.forEachIndexed { index, monthLabel ->
            val rawVal = values.getOrElse(index) { 0f }.coerceAtLeast(0f)
            val ratio = if (rawVal <= 0f) 0.02f else (rawVal / effectiveMax).coerceIn(0.08f, 1f)
            val barHeight = ratio * chartHeight
            val centerX = leftAxisWidth + slotWidth * index + slotWidth / 2f
            val left = centerX - barWidth / 2f
            val right = centerX + barWidth / 2f
            val top = chartBottom - barHeight

            barRect.set(left, top, right, chartBottom)
            val radius = 7f * d
            val isHighlighted = index == months.lastIndex || rawVal > 0f
            val paint = if (isHighlighted) activeBarPaint else inactiveBarPaint
            canvas.drawRoundRect(barRect, radius, radius, paint)

            axisTextPaint.textAlign = Paint.Align.CENTER
            val labelPaint = axisTextPaint.apply {
                color = if (index == months.lastIndex) Color.parseColor("#1D63ED") else Color.parseColor("#64748B")
                isFakeBoldText = index == months.lastIndex
            }
            canvas.drawText(monthLabel, centerX, height - 4f * d, labelPaint)
            axisTextPaint.textAlign = Paint.Align.LEFT
            axisTextPaint.color = Color.parseColor("#94A3B8")
            axisTextPaint.isFakeBoldText = false
        }
    }
}