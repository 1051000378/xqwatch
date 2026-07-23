package com.xiaoqu.watch.device.sensor

/**
 * 加速度计抬手亮屏控制器接口
 *
 * 检测用户抬手动作，自动唤醒屏幕。
 * 熄屏由系统 SCREEN_OFF_TIMEOUT 管理，本控制器只负责亮屏。
 *
 * 实现策略：
 * - 优先使用 TYPE_WRIST_TILT_GESTURE（方案D，系统级手势识别）
 * - 不支持时降级为 TYPE_ACCELEROMETER Z轴变化趋势检测（方案C）
 *
 * 使用方式：
 * - MainActivity.onCreate → start()
 * - MainActivity.onDestroy → stop()
 * - NFC 操作开始 → pause()（防止打卡时误熄屏）
 * - NFC 操作结束 → resume()
 */
interface AccelerometerWakeController {

    /** 开始监听传感器（注册 SensorEventListener） */
    fun start()

    /** 停止监听（注销 SensorEventListener，释放资源） */
    fun stop()

    /**
     * 暂停亮屏检测
     * NFC 操作中调用，防止贴卡姿势导致误熄屏。
     * 覆盖四种 NFC 场景：考勤打卡、任务单个打卡、任务批量打卡、硬件开锁
     */
    fun pause()

    /** 恢复亮屏检测 */
    fun resume()
}
