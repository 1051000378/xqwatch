package com.xiaoqu.watch.data.bluetooth

/**
 * iBeacon 设备（BLE 扫描结果解析后）
 * 用于上报服务端和特殊模式 RSSI 追踪
 */
data class IBeaconDevice(
    /** 蓝牙 MAC 地址 */
    val mac: String,
    /** 信号强度 (dBm, 负值, 如 -65) */
    val rssi: Int,
    /** iBeacon UUID */
    val uuid: String,
    /** iBeacon Major */
    val major: Int,
    /** iBeacon Minor */
    val minor: Int,
    /** 发射功率 (dBm) */
    val txPower: Int,
    /** 设备名称 */
    val name: String
)
