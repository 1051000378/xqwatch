package com.xiaoqu.watch.device.sensor

/**
 * 振动方案数据类
 * 对应旧版 shockStore.js 中的振动参数
 *
 * 振动算法：外层循环 shockCycleTimes 次，每次内层振动 shockTimes 次，
 * 每次振动 shockTime 秒，振动间休息 shockIntervalTime 秒
 */
data class VibrationPattern(
    /** 方案 ID（2-13） */
    val planId: Int,
    /** 方案名称 */
    val planName: String,
    /** 单次振动时长（秒，支持小数如 0.5） */
    val shockTime: Float,
    /** 每频次振动次数 */
    val shockTimes: Int,
    /** 振动间休息时长（秒，支持小数如 0.5） */
    val shockIntervalTime: Float,
    /** 频次循环次数 */
    val shockCycleTimes: Int,
    /** 是否启用振动 */
    val shockState: Boolean = true,
    /** 是否启用声音 */
    val voiceState: Boolean = true,
    /** 音频资源 ID（R.raw.xxx），0 表示无音频 */
    val audioResId: Int = 0
)
