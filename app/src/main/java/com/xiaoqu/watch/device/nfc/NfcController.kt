package com.xiaoqu.watch.device.nfc

/**
 * NFC/RFID 控制接口（硬件抽象层）
 * 封装 NFC 开关和读卡操作，换设备时只需替换实现类
 */
interface NfcController {
    /** NFC 是否已开启 */
    fun isOpen(): Boolean
    /** 开启 NFC 电源 */
    fun open()
    /** 关闭 NFC 电源 */
    fun close()
    /** 开始轮询读卡，读到卡后回调 nfcId */
    fun startScan(callback: (nfcId: String) -> Unit)
    /** 停止轮询 */
    fun stopScan()
}
