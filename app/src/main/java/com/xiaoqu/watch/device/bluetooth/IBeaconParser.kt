package com.xiaoqu.watch.device.bluetooth

import android.bluetooth.le.ScanResult
import com.xiaoqu.watch.data.bluetooth.IBeaconDevice

/**
 * iBeacon 广播数据解析器
 *
 * iBeacon 标准广播格式（Manufacturer Specific Data）：
 * - Company ID: 0x004C (Apple)
 * - Beacon Type: 0x02, 0x15
 * - UUID: 16 bytes
 * - Major: 2 bytes (big-endian)
 * - Minor: 2 bytes (big-endian)
 * - TX Power: 1 byte (signed)
 *
 * 过滤规则（来自旧版 blueUtils.js）：
 * - 设备名包含 "RFstar"
 * - 0 < txPower <= 100
 * - UUID/Major/Minor 均有效
 */
object IBeaconParser {

    /** iBeacon 标识：Company ID (0x4C00 little-endian) + Type (0x0215) */
    private const val IBEACON_COMPANY_ID = 0x004C
    private const val IBEACON_TYPE_BYTE1 = 0x02.toByte()
    private const val IBEACON_TYPE_BYTE2 = 0x15.toByte()

    /** 设备名过滤关键字 */
    private const val DEVICE_NAME_FILTER = "RFstar"

    /**
     * 从 BLE 扫描结果解析 iBeacon 设备
     * @return 解析成功且通过过滤返回 IBeaconDevice，否则 null
     */
    fun parse(scanResult: ScanResult): IBeaconDevice? {
        val record = scanResult.scanRecord ?: return null
        val deviceName = record.deviceName ?: scanResult.device?.name ?: ""

        // 过滤：设备名必须包含 RFstar
        if (!deviceName.contains(DEVICE_NAME_FILTER, ignoreCase = true)) return null

        // 从 Manufacturer Specific Data 中解析 iBeacon
        val mfgData = record.getManufacturerSpecificData(IBEACON_COMPANY_ID)
            ?: return null

        // 检查 iBeacon 类型标识（前 2 字节）
        if (mfgData.size < 23) return null
        if (mfgData[0] != IBEACON_TYPE_BYTE1 || mfgData[1] != IBEACON_TYPE_BYTE2) return null

        // 解析 UUID（字节 2-17）
        val uuid = buildString {
            for (i in 2..17) {
                append(String.format("%02X", mfgData[i]))
                if (i == 5 || i == 7 || i == 9 || i == 11) append("-")
            }
        }

        // 解析 Major（字节 18-19，big-endian）
        val major = ((mfgData[18].toInt() and 0xFF) shl 8) or (mfgData[19].toInt() and 0xFF)

        // 解析 Minor（字节 20-21，big-endian）
        val minor = ((mfgData[20].toInt() and 0xFF) shl 8) or (mfgData[21].toInt() and 0xFF)

        // 解析 TX Power（字节 22，signed byte）
        val txPower = mfgData[22].toInt()

        // 过滤：功率有效且 UUID/Major/Minor 非空
        if (txPower <= 0 || txPower > 100) return null
        if (uuid.isBlank() || major == 0 && minor == 0) return null

        val mac = scanResult.device?.address ?: return null

        return IBeaconDevice(
            mac = mac,
            rssi = scanResult.rssi,
            uuid = uuid,
            major = major,
            minor = minor,
            txPower = txPower,
            name = deviceName
        )
    }
}
