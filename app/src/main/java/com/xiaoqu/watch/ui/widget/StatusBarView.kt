package com.xiaoqu.watch.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.xiaoqu.watch.R

/**
 * 自定义状态栏 View（按原型图 V3 样式）
 * 左侧：蓝牙圆点 + 4G 信号条
 * 右侧：电池壳 + 填充条
 *
 * 使用方式：在布局中引入，通过 update* 方法更新状态
 */
class StatusBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // ===== 状态数据 =====
    private var bluetoothOn = true
    private var signalLevel = 4       // 0-4
    private var batteryLevel = -1      // -1=未获取，0-100=实际电量
    private var isCharging = false

    // ===== 画笔 =====
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // ===== 颜色常量 =====
    private val colorGreen = context.getColor(R.color.success)
    private val colorOrange = context.getColor(R.color.warning)
    private val colorRed = context.getColor(R.color.error)
    private val colorWhite = 0xFFFFFFFF.toInt()
    private val colorDim = 0x26FFFFFF   // 白色 15% 透明度
    private val colorBorder = 0x59FFFFFF // 白色 35% 透明度

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = height.toFloat()
        val centerY = h / 2

        // ===== 左侧：蓝牙圆点 + 信号条 =====
        drawBluetoothDot(canvas, 8f, centerY)

        // ===== 右侧：电池图标（固定位置）+ 电量百分比（电池左侧） =====
        val batteryStartX = width - 50f
        drawBattery(canvas, batteryStartX, centerY)
        drawBatteryText(canvas, batteryStartX - 4f, centerY)
    }

    /** 绘制蓝牙状态圆点 */
    private fun drawBluetoothDot(canvas: Canvas, x: Float, centerY: Float) {
        val radius = 5f
        paint.style = Paint.Style.FILL
        paint.color = if (bluetoothOn) colorGreen else colorDim
        canvas.drawCircle(x, centerY, radius, paint)
    }

    /** 绘制 4G 信号条（4 个递增高度的竖条） */
    private fun drawSignalBars(canvas: Canvas, startX: Float, centerY: Float) {
        val barWidth = 3f
        val gap = 2f
        val maxHeight = 16f
        val heights = floatArrayOf(5f, 8f, 12f, maxHeight)

        for (i in 0..3) {
            paint.style = Paint.Style.FILL
            paint.color = if (i < signalLevel) colorWhite else colorDim
            val x = startX + i * (barWidth + gap)
            val barH = heights[i]
            val top = centerY + maxHeight / 2 - barH
            val rect = RectF(x, top, x + barWidth, centerY + maxHeight / 2)
            canvas.drawRoundRect(rect, 1.5f, 1.5f, paint)
        }
    }

    /** 获取电池状态颜色（统一逻辑） */
    private fun getBatteryColor(): Int = when {
        isCharging -> colorGreen
        batteryLevel <= 10 -> colorRed
        batteryLevel <= 20 -> colorOrange
        batteryLevel <= 60 -> colorWhite
        else -> colorGreen
    }

    /** 绘制电池图标（壳 + 填充条 + 凸起 + 内部文字/闪电） */
    private fun drawBattery(canvas: Canvas, startX: Float, centerY: Float) {
        val shellW = 28f
        val shellH = 13f
        val shellTop = centerY - shellH / 2
        val cornerR = 4f

        // 电池壳边框
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = if (batteryLevel <= 10 && !isCharging) colorRed else colorBorder
        val shellRect = RectF(startX, shellTop, startX + shellW, shellTop + shellH)
        canvas.drawRoundRect(shellRect, cornerR, cornerR, paint)

        // 电池填充条
        paint.style = Paint.Style.FILL
        paint.color = getBatteryColor()
        val fillPadding = 2.5f
        val fillMaxW = shellW - fillPadding * 2
        val fillW = fillMaxW * batteryLevel.coerceAtLeast(0) / 100f
        val fillRect = RectF(
            startX + fillPadding,
            shellTop + fillPadding,
            startX + fillPadding + fillW,
            shellTop + shellH - fillPadding
        )
        canvas.drawRoundRect(fillRect, 2f, 2f, paint)

        // 充电时在电池内部画闪电
        if (isCharging) {
            paint.style = Paint.Style.FILL
            paint.color = 0xFFFFFFFF.toInt()
            paint.textSize = 11f
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            val metrics = paint.fontMetrics
            val baselineY = centerY - (metrics.ascent + metrics.descent) / 2
            canvas.drawText("⚡", startX + shellW / 2, baselineY, paint)
            paint.textAlign = Paint.Align.LEFT
            paint.typeface = android.graphics.Typeface.DEFAULT
        }

        // 电池凸起（右侧小矩形）
        paint.color = if (batteryLevel <= 10 && !isCharging) colorRed else colorBorder
        val nubW = 3f
        val nubH = 7f
        val nubRect = RectF(
            startX + shellW + 1f,
            centerY - nubH / 2,
            startX + shellW + 1f + nubW,
            centerY + nubH / 2
        )
        canvas.drawRoundRect(nubRect, 1.5f, 1.5f, paint)
    }

    /** 绘制电量百分比（电池图标左侧） */
    private fun drawBatteryText(canvas: Canvas, rightEdge: Float, centerY: Float) {
        if (batteryLevel < 0) return
        val text = "${batteryLevel}%"
        paint.style = Paint.Style.FILL
        paint.color = getBatteryColor()
        paint.textSize = 16f
        paint.textAlign = Paint.Align.RIGHT
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val metrics = paint.fontMetrics
        val baselineY = centerY - (metrics.ascent + metrics.descent) / 2
        canvas.drawText(text, rightEdge, baselineY, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = android.graphics.Typeface.DEFAULT
    }

    // ===== 更新方法 =====

    /** 更新蓝牙状态 */
    fun updateBluetooth(isOn: Boolean) {
        bluetoothOn = isOn
        invalidate()
    }

    /** 信号已改为 Toast 提示，状态栏不再显示 */
    fun updateSignal(level: Int) {
        // 不再绘制信号条，无需 invalidate
    }

    /** 更新电池状态 */
    fun updateBattery(level: Int, charging: Boolean) {
        batteryLevel = level.coerceIn(0, 100)
        isCharging = charging
        invalidate()
    }
}
