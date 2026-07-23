package com.xiaoqu.watch.device.sensor

import com.xiaoqu.watch.R

/**
 * 13 种默认振动方案
 * 对应旧版 shockStore.js 中的 shockParams
 * 参数可被服务端下发覆盖
 */
object VibrationDefaults {

    /** 根据 planId 获取默认振动方案 */
    fun getPattern(planId: Int): VibrationPattern? = patterns[planId]

    /** 所有默认方案 */
    val patterns: Map<Int, VibrationPattern> = mapOf(
        // planId 2: 新消息（推送新任务时震动+语音）
        2 to VibrationPattern(
            planId = 2, planName = "新消息",
            shockTime = 1f, shockTimes = 2, shockIntervalTime = 1f, shockCycleTimes = 1,
            audioResId = R.raw.new_message
        ),
        // planId 3: 未读提醒
        3 to VibrationPattern(
            planId = 3, planName = "未读提醒",
            shockTime = 1f, shockTimes = 3, shockIntervalTime = 1f, shockCycleTimes = 1,
            audioResId = 0
        ),
        // planId 4: 单次打卡成功
        4 to VibrationPattern(
            planId = 4, planName = "单次打卡成功",
            shockTime = 1f, shockTimes = 1, shockIntervalTime = 0f, shockCycleTimes = 1,
            audioResId = R.raw.punch_success
        ),
        // planId 5: 批量打卡成功
        5 to VibrationPattern(
            planId = 5, planName = "批量打卡成功",
            shockTime = 1f, shockTimes = 2, shockIntervalTime = 1f, shockCycleTimes = 1,
            audioResId = R.raw.punch_success
        ),
        // planId 6: 进入打卡范围
        6 to VibrationPattern(
            planId = 6, planName = "进入打卡范围",
            shockTime = 1f, shockTimes = 1, shockIntervalTime = 0f, shockCycleTimes = 1,
            audioResId = R.raw.open_success
        ),
        // planId 7: 打卡失败
        7 to VibrationPattern(
            planId = 7, planName = "打卡失败",
            shockTime = 1f, shockTimes = 3, shockIntervalTime = 1f, shockCycleTimes = 2,
            audioResId = 0
        ),
        // planId 8: NFC 开启
        8 to VibrationPattern(
            planId = 8, planName = "NFC开启",
            shockTime = 1f, shockTimes = 1, shockIntervalTime = 0f, shockCycleTimes = 1,
            audioResId = R.raw.open_punch
        ),
        // planId 9: NFC 关闭
        9 to VibrationPattern(
            planId = 9, planName = "NFC关闭",
            shockTime = 1f, shockTimes = 1, shockIntervalTime = 0f, shockCycleTimes = 1,
            audioResId = R.raw.close_punch
        ),
        // planId 10: 离线
        10 to VibrationPattern(
            planId = 10, planName = "离线",
            shockTime = 1f, shockTimes = 2, shockIntervalTime = 1f, shockCycleTimes = 1,
            audioResId = R.raw.offline
        ),
        // planId 11: 开门失败
        11 to VibrationPattern(
            planId = 11, planName = "开门失败",
            shockTime = 1f, shockTimes = 2, shockIntervalTime = 1f, shockCycleTimes = 1,
            audioResId = R.raw.open_failed
        ),
        // planId 12: 无权限开门
        12 to VibrationPattern(
            planId = 12, planName = "无权限开门",
            shockTime = 1f, shockTimes = 2, shockIntervalTime = 1f, shockCycleTimes = 1,
            audioResId = R.raw.no_auth_open
        ),
        // planId 13: 正在开锁
        13 to VibrationPattern(
            planId = 13, planName = "正在开锁",
            shockTime = 1f, shockTimes = 1, shockIntervalTime = 0f, shockCycleTimes = 1,
            audioResId = R.raw.open_locking
        )
    )
}
