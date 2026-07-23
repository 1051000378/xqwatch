package com.xiaoqu.watch.device.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.xiaoqu.watch.device.screen.ScreenController
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * FISE 手表加速度计抬手亮屏实现
 *
 * 双模式策略：
 * - 方案D：TYPE_WRIST_TILT_GESTURE（type=26），系统级手势识别，最省电最准确
 * - 方案E：倾斜角度检测 + 低通滤波 + 状态机，成熟方案（Android Wear/小米手环同类思路）
 *
 * 方案E核心逻辑（v5 倾斜角度）：
 * 用加速度计三轴(x,y,z)计算手表面与水平面的倾斜角度：
 *   tiltAngle = atan2(z, sqrt(x²+y²)) × 180/π
 *
 * 倾斜角度比原始Z值稳定得多（atan2 归一化消除了加速度大小波动）：
 * - 手臂下垂：角度 10~25°（稳定）  vs Z值 1~3（跳动大）
 * - 看表姿势：角度 55~75°（稳定）  vs Z值 7~9（跳动大）
 * - 小幅摆动：角度 30~45°（小幅）  vs Z值 -2~18（剧烈跳动）
 *
 * 再对角度做低通滤波 + 状态机，实现稳定的抬手检测。
 */
@Singleton
class FiseAccelerometerWake @Inject constructor(
    @ApplicationContext private val context: Context,
    private val screenController: ScreenController
) : AccelerometerWakeController, SensorEventListener {

    companion object {
        /** 低通滤波系数（作用于角度值，0.8 约 1~2 秒达到稳定） */
        private const val ALPHA = 0.8f
        /** 下垂角度阈值（度）：滤波后角度低于此值认为手臂已下垂 */
        private const val ANGLE_DOWN = 30f
        /** 抬起角度阈值（度）：滤波后角度高于此值认为手臂已抬起看表 */
        private const val ANGLE_UP = 50f
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    /** 是否已暂停（NFC操作中） */
    private var paused = false
    /** 是否使用方案D（WRIST_TILT） */
    private var useWristTilt = false
    /** 是否已启动 */
    private var started = false

    // === 方案E：倾斜角度 + 低通滤波 + 状态机 ===

    /** 低通滤波后的倾斜角度（度） */
    private var filteredAngle = 0f
    /** 是否已初始化滤波值 */
    private var filterInitialized = false

    /**
     * 手臂状态机
     * - UNKNOWN: 初始状态，等待首次进入 DOWN
     * - DOWN: 手臂下垂（角度 < ANGLE_DOWN），等待抬手
     * - TRIGGERED: 已触发亮屏，等待手臂放下后重新进入 DOWN
     */
    private enum class ArmState { UNKNOWN, DOWN, TRIGGERED }
    private var armState = ArmState.UNKNOWN

    /**
     * 开始监听传感器
     * 优先尝试 WRIST_TILT（方案D），不支持则降级倾斜角度检测（方案E）
     */
    override fun start() {
        if (started) return

        // 方案D：优先尝试 TYPE_WRIST_TILT_GESTURE (type=26, API 20+)
        val wristTilt = sensorManager.getDefaultSensor(26)
        if (wristTilt != null) {
            sensorManager.registerListener(this, wristTilt, SensorManager.SENSOR_DELAY_NORMAL)
            useWristTilt = true
            started = true
            Timber.i("抬手亮屏: 使用方案D（WRIST_TILT_GESTURE传感器）")
            return
        }

        // 方案E：降级使用加速度计倾斜角度检测
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
            useWristTilt = false
            started = true
            Timber.i("抬手亮屏: 使用方案E（倾斜角度+低通滤波），WRIST_TILT不可用")
        } else {
            Timber.w("抬手亮屏: 无可用传感器，功能不可用")
        }
    }

    /** 停止监听，释放传感器资源 */
    override fun stop() {
        if (!started) return
        sensorManager.unregisterListener(this)
        started = false
        resetState()
        Timber.d("抬手亮屏: 已停止")
    }

    /** 暂停检测（NFC操作中调用） */
    override fun pause() {
        paused = true
        Timber.d("抬手亮屏: 已暂停（NFC操作中）")
    }

    /** 恢复检测 */
    override fun resume() {
        paused = false
        resetState()
        Timber.d("抬手亮屏: 已恢复")
    }

    // === SensorEventListener 回调 ===

    override fun onSensorChanged(event: SensorEvent) {
        if (paused) return

        if (useWristTilt) {
            // 方案D：收到 WRIST_TILT 事件即为抬手动作
            wakeScreenIfOff()
            return
        }

        // 方案E：三轴倾斜角度检测
        detectWristRaise(event.values[0], event.values[1], event.values[2])
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // === 方案E 核心逻辑 ===

    /**
     * 倾斜角度 + 低通滤波 + 状态机
     *
     * 1. 用三轴加速度计算手表面与水平面的倾斜角度（0~90°）
     *    tiltAngle = atan2(z, sqrt(x²+y²)) × 180/π
     *    - 手表面朝上（看表）：~70°
     *    - 手臂自然下垂：~15°
     *    - 角度值天然比原始 Z 值稳定（atan2 归一化消除加速度大小波动）
     *
     * 2. 低通滤波进一步平滑角度值
     *
     * 3. 状态机：
     *    UNKNOWN ──[angle < 30°]──► DOWN ──[angle > 50°]──► TRIGGERED(亮屏)
     *                                ▲                            │
     *                                └────[angle < 30°]───────────┘
     */
    private fun detectWristRaise(x: Float, y: Float, z: Float) {
        // 计算倾斜角度（手表面与水平面的夹角，0~90°）
        val horizontal = sqrt(x * x + y * y)
        val rawAngle = Math.toDegrees(atan2(z.toDouble(), horizontal.toDouble())).toFloat()

        // 低通滤波：平滑角度变化
        if (!filterInitialized) {
            filteredAngle = rawAngle
            filterInitialized = true
        } else {
            filteredAngle = ALPHA * filteredAngle + (1 - ALPHA) * rawAngle
        }

        // 状态机转换
        when (armState) {
            ArmState.UNKNOWN -> {
                // 初始状态：等待手臂明确下垂
                if (filteredAngle < ANGLE_DOWN) {
                    armState = ArmState.DOWN
                    Timber.d("抬手亮屏: 状态 UNKNOWN→DOWN (angle=%.0f°)", filteredAngle)
                }
            }
            ArmState.DOWN -> {
                // 手臂下垂：检测是否抬起到看表姿势
                if (filteredAngle > ANGLE_UP) {
                    wakeScreenIfOff()
                    armState = ArmState.TRIGGERED
                    Timber.d("抬手亮屏: 状态 DOWN→TRIGGERED (angle=%.0f°)", filteredAngle)
                }
            }
            ArmState.TRIGGERED -> {
                // 已触发：等待手臂放下
                if (filteredAngle < ANGLE_DOWN) {
                    armState = ArmState.DOWN
                    Timber.d("抬手亮屏: 状态 TRIGGERED→DOWN (angle=%.0f°)", filteredAngle)
                }
            }
        }
    }

    /** 屏幕未亮时才发送亮屏指令，防止重复广播 */
    private fun wakeScreenIfOff() {
        if (!screenController.isScreenOn()) {
            Timber.d("抬手亮屏: 检测到抬手，唤醒屏幕")
            screenController.turnOn()
        }
    }

    /** 重置状态 */
    private fun resetState() {
        filteredAngle = 0f
        filterInitialized = false
        armState = ArmState.UNKNOWN
    }
}
