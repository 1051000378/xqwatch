package com.xiaoqu.watch.device.nfc

import kotlinx.coroutines.*
import timber.log.Timber
import java.io.BufferedReader
import java.io.File
import java.io.FileReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FISE 定制 ROM NFC/RFID 控制实现
 * 通过 sysfs 文件读写控制 RFID 模块（FISE ROM 特有）
 *
 * 硬件接口：
 * - 上电：读 /sys/bus/i2c/drivers/rfid/1-0050/power_on
 * - 断电：读 /sys/bus/i2c/drivers/rfid/1-0050/power_off
 * - 读卡：读 /sys/bus/i2c/drivers/rfid/1-0050/typeA_id（轮询）
 */
@Singleton
class FiseNfcController @Inject constructor() : NfcController {

    companion object {
        /** RFID 上电文件路径 */
        private const val RFID_POWER_ON = "/sys/bus/i2c/drivers/rfid/1-0050/power_on"
        /** RFID 断电文件路径 */
        private const val RFID_POWER_OFF = "/sys/bus/i2c/drivers/rfid/1-0050/power_off"
        /** RFID 读卡文件路径 */
        private const val RFID_TYPEA_ID = "/sys/bus/i2c/drivers/rfid/1-0050/typeA_id"
        /** 轮询间隔（毫秒） */
        private const val SCAN_INTERVAL_MS = 1000L
    }

    /** NFC 开关状态 */
    private var _isOpen = false

    /** 轮询协程 Job */
    private var scanJob: Job? = null

    /** 协程作用域 */
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun isOpen(): Boolean = _isOpen

    /** 开启 NFC：读 power_on 文件触发硬件上电 */
    override fun open() {
        Timber.d("NFC控制: 开启")
        readFile(RFID_POWER_ON)
        _isOpen = true
    }

    /** 关闭 NFC：读 power_off 文件触发硬件断电，停止轮询 */
    override fun close() {
        Timber.d("NFC控制: 关闭")
        stopScan()
        readFile(RFID_POWER_OFF)
        _isOpen = false
    }

    /**
     * 开始轮询读卡
     * 每 1 秒读一次 typeA_id 文件，解析出卡号后回调
     * @param callback 读到卡后的回调，参数为 nfcId
     */
    override fun startScan(callback: (nfcId: String) -> Unit) {
        // 先停止已有的轮询
        stopScan()

        Timber.d("NFC控制: 开始轮询读卡")
        scanJob = scope.launch {
            while (isActive) {
                try {
                    val content = readFile(RFID_TYPEA_ID)
                    if (content.isNotEmpty()) {
                        // 解析卡号：取第 12 位之后的内容，去除空格
                        // 对应旧版：typeaId.substring(12).replace(/\s*/g, "")
                        val nfcId = if (content.length > 12) {
                            content.substring(12).replace("\\s+".toRegex(), "")
                        } else {
                            content.replace("\\s+".toRegex(), "")
                        }

                        // 非空且非全零才算有效卡号（全零=无卡贴近）
                        if (nfcId.isNotEmpty() && nfcId.any { it != '0' }) {
                            Timber.d("NFC控制: 读到卡号 $nfcId")
                            // 先回调再退出循环（不能先 stopScan，会 cancel 自己的协程）
                            withContext(Dispatchers.Main) {
                                callback(nfcId)
                            }
                            // 回调完成后退出轮询，不再读卡
                            return@launch
                        }
                    }
                } catch (e: Exception) {
                    Timber.w(e, "NFC控制: 读卡异常")
                }
                delay(SCAN_INTERVAL_MS)
            }
        }
    }

    /** 停止轮询 */
    override fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        Timber.d("NFC控制: 停止轮询")
    }

    /**
     * 读取 sysfs 文件内容
     * @param path 文件路径
     * @return 文件内容（读取失败返回空字符串）
     */
    private fun readFile(path: String): String {
        return try {
            val file = File(path)
            if (!file.exists()) {
                Timber.w("NFC控制: 文件不存在 $path")
                return ""
            }
            BufferedReader(FileReader(file)).use { reader ->
                reader.readLine() ?: ""
            }
        } catch (e: Exception) {
            Timber.w(e, "NFC控制: 读取文件失败 $path")
            ""
        }
    }
}
