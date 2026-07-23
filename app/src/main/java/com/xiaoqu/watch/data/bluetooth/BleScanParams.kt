package com.xiaoqu.watch.data.bluetooth

/**
 * 蓝牙扫描参数（服务端通过 MQTT type=4 下发，本地有默认值兜底）
 * 对应旧版 bluetoothStore.js 的 dictParams
 */
data class BleScanParams(
    /** 常规模式扫描轮数 */
    val bluetoothRoutineCycle: Int = 1,
    /** 常规模式每轮扫描时间（秒） */
    val bluetoothRoutineCycleTime: Int = 20,
    /** 常规模式采样次数 */
    val bluetoothRoutineCycleTimes: Int = 1,
    /** 特殊模式扫描轮数 */
    val bluetoothSpecialCycle: Int = 5,
    /** 特殊模式采样次数（也是信标移除阈值） */
    val bluetoothSpecialCycleTimes: Int = 5,
    /** RSSI 信号强度阈值（平均值 >= 此值判定为在范围内） */
    val bluetoothSign: Int = 1,
    /** 特殊模式→常规模式超时（秒） */
    val specialToRoutineTime: Int = 3
) {
    /** 常规模式扫描时长（毫秒） */
    val routineScanMs: Long
        get() = ((bluetoothRoutineCycle - bluetoothRoutineCycleTime).coerceAtLeast(1)) * 1000L

    /** 常规模式休息时长（毫秒） */
    val routineRestMs: Long
        get() = bluetoothRoutineCycleTime * 1000L

    /** 特殊模式扫描时长（毫秒） */
    val specialScanMs: Long
        get() = ((bluetoothSpecialCycle - bluetoothSpecialCycleTimes).coerceAtLeast(1)) * 1000L

    /** 特殊模式休息时长（毫秒） */
    val specialRestMs: Long
        get() = bluetoothSpecialCycleTimes * 1000L

    /** 特殊→常规超时（毫秒） */
    val specialTimeoutMs: Long
        get() = specialToRoutineTime * 1000L

    companion object {
        /** 从 MQTT JSON 解析参数，缺失字段用默认值 */
        fun fromJson(json: org.json.JSONObject): BleScanParams {
            return BleScanParams(
                bluetoothRoutineCycle = json.optInt("bluetoothRoutineCycle", 1),
                bluetoothRoutineCycleTime = json.optInt("bluetoothRoutineCycleTime", 20),
                bluetoothRoutineCycleTimes = json.optInt("bluetoothRoutineCycleTimes", 1),
                bluetoothSpecialCycle = json.optInt("bluetoothSpecialCycle", 5),
                bluetoothSpecialCycleTimes = json.optInt("bluetoothSpecialCycleTimes", 5),
                bluetoothSign = json.optInt("bluetoothSign", 1),
                specialToRoutineTime = json.optInt("specialToRoutineTime", 3)
            )
        }
    }
}
