package com.xiaoqu.watch.device.sensor

/**
 * 振动控制接口（硬件抽象层）
 * 封装简单振动和方案振动（含循环+音频）
 */
interface VibrationController {
    /** 执行一次简单振动 */
    fun vibrate(durationMs: Long)
    /** 按方案执行振动（含循环和音频反馈，不检查开关，直接执行） */
    fun executePattern(pattern: VibrationPattern)
    /**
     * 按 planId 执行振动（推荐使用）
     * 内部完成：获取方案（优先服务端参数）→ 双层开关检查 → 音量控制
     * 调用方无需关心参数来源和开关逻辑
     */
    fun executeByPlanId(planId: Int)
    /** 停止当前振动 */
    fun stop()
}
