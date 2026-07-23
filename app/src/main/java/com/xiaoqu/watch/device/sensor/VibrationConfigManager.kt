package com.xiaoqu.watch.device.sensor

import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 震动参数管理器
 * 存储服务端通过 MQTT 下发的振动方案和用户配置，供 FiseVibrationController 使用。
 *
 * 数据来源：
 * - MQTT type=7 → updateShockParams()：覆盖振动方案参数
 * - MQTT type=8 → updateUserConfig()：更新用户级开关和音量
 *
 * 不持久化：MQTT 重连后服务端会重新下发，内存存储即可。
 *
 * 线程安全：serverParams 用 ConcurrentHashMap，用户配置用 @Volatile。
 */
@Singleton
class VibrationConfigManager @Inject constructor() {

    /** 服务端下发的振动方案（planId → 参数），覆盖 VibrationDefaults */
    private val serverParams = ConcurrentHashMap<Int, VibrationPattern>()

    /** 用户级震动开关（MQTT type=8 下发，默认开启） */
    @Volatile
    var userShockEnabled = true

    /** 用户级语音开关（MQTT type=8 下发，默认开启） */
    @Volatile
    var userVoiceEnabled = true

    /** 用户级音量 0~1.0（MQTT type=8 下发 voiceValue/100，默认 0.5） */
    @Volatile
    var voiceVolume = 0.5f

    /**
     * 获取振动方案：优先服务端参数，没有则用默认
     * @param planId 方案 ID（2-13）
     * @return 振动方案，不存在返回 null
     */
    fun getPattern(planId: Int): VibrationPattern? {
        return serverParams[planId] ?: VibrationDefaults.getPattern(planId)
    }

    /**
     * MQTT type=7：更新振动方案参数
     *
     * JSON 格式：
     * ```json
     * {
     *   "2": { "planName":"新消息", "shockTime":1, "shockTimes":2,
     *          "shockIntervalTime":1, "shockCycleTimes":1, "shockState":1, "voiceState":1 },
     *   "3": { ... },
     *   ...
     * }
     * ```
     *
     * 注意：服务端不下发 audioResId，从 VibrationDefaults 补上（音频映射是客户端固定的）。
     * shockState/voiceState 服务端为 Int(0/1)，需转 Boolean。
     */
    fun updateShockParams(shockSet: JSONObject) {
        try {
            val keys = shockSet.keys()
            var count = 0
            while (keys.hasNext()) {
                val key = keys.next()
                val planId = key.toIntOrNull() ?: continue
                val obj = shockSet.optJSONObject(key) ?: continue

                // audioResId 从默认方案获取（服务端不下发此字段）
                val defaultPattern = VibrationDefaults.getPattern(planId)
                val audioResId = defaultPattern?.audioResId ?: 0

                serverParams[planId] = VibrationPattern(
                    planId = planId,
                    planName = obj.optString("planName", ""),
                    shockTime = obj.optDouble("shockTime", 1.0).toFloat(),
                    shockTimes = obj.optInt("shockTimes", 1),
                    shockIntervalTime = obj.optDouble("shockIntervalTime", 0.0).toFloat(),
                    shockCycleTimes = obj.optInt("shockCycleTimes", 1),
                    shockState = obj.optInt("shockState", 1) == 1,
                    voiceState = obj.optInt("voiceState", 1) == 1,
                    audioResId = audioResId
                )
                count++
            }
            Timber.d("VibrationConfig: 更新 %d 个振动方案", count)
        } catch (e: Exception) {
            Timber.w(e, "VibrationConfig: 振动方案解析异常")
        }
    }

    /**
     * MQTT type=8：更新用户配置
     *
     * JSON 格式：
     * ```json
     * { "imei":"xxx", "shockState":1, "voiceState":1, "voiceValue":50, "blueWorkState":1 }
     * ```
     *
     * shockState/voiceState: 0=关闭, 1=开启
     * voiceValue: 0~100 整数，转为 0~1.0
     * blueWorkState: 不处理（属于蓝牙模块）
     */
    fun updateUserConfig(json: JSONObject) {
        try {
            userShockEnabled = json.optInt("shockState", 1) == 1
            userVoiceEnabled = json.optInt("voiceState", 1) == 1
            val rawVolume = json.optInt("voiceValue", 50).coerceIn(0, 100)
            voiceVolume = rawVolume / 100f
            Timber.d("VibrationConfig: 用户配置更新 shock=%b voice=%b volume=%.2f",
                userShockEnabled, userVoiceEnabled, voiceVolume)
        } catch (e: Exception) {
            Timber.w(e, "VibrationConfig: 用户配置解析异常")
        }
    }
}
