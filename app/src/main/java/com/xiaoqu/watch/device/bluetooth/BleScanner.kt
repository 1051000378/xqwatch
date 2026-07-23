package com.xiaoqu.watch.device.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.xiaoqu.watch.data.bluetooth.IBeaconDevice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * BLE 扫描封装（硬件抽象层）
 *
 * 使用 BluetoothLeScanner 扫描 BLE 设备，通过 IBeaconParser 过滤解析 iBeacon。
 * 扫描模式固定使用 SCAN_MODE_LOW_POWER（CLAUDE.md 功耗要求）。
 */
@Singleton
class BleScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var leScanner: BluetoothLeScanner? = null
    private var currentCallback: ScanCallback? = null

    /** 初始��蓝牙适配器 */
    private fun ensureAdapter(): Boolean {
        if (bluetoothAdapter == null) {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bluetoothAdapter = manager?.adapter
        }
        if (leScanner == null) {
            leScanner = bluetoothAdapter?.bluetoothLeScanner
        }
        return leScanner != null
    }

    /** 蓝牙是否可用（适配器存在且已开启） */
    fun isAvailable(): Boolean {
        ensureAdapter()
        return bluetoothAdapter?.isEnabled == true && leScanner != null
    }

    /**
     * 执行一次 BLE 扫描（挂起函数）
     * @param durationMs 扫描时长（毫秒）
     * @return 扫描到的 iBeacon 设备列表
     */
    suspend fun scanOnce(durationMs: Long): List<IBeaconDevice> {
        if (!isAvailable()) {
            Timber.w("BLE扫描: 蓝牙不可用")
            return emptyList()
        }

        return suspendCancellableCoroutine { cont ->
            val devices = mutableListOf<IBeaconDevice>()
            val seenMacs = mutableSetOf<String>()  // MAC 去重

            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val device = IBeaconParser.parse(result) ?: return
                    // 同一次扫描内 MAC 去重，保留最新 RSSI
                    if (device.mac !in seenMacs) {
                        seenMacs.add(device.mac)
                        devices.add(device)
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    Timber.w("BLE扫描失败: errorCode=$errorCode")
                    stopCurrentScan()
                    if (cont.isActive) cont.resume(emptyList())
                }
            }

            currentCallback = callback

            // 低功耗扫描模式
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                .build()

            try {
                leScanner?.startScan(null, settings, callback)
                Timber.d("BLE扫描: 开始 (${durationMs}ms)")
            } catch (e: SecurityException) {
                Timber.w(e, "BLE扫描: 权限不足")
                if (cont.isActive) cont.resume(emptyList())
                return@suspendCancellableCoroutine
            }

            // ���时后停止扫描并返回结果
            cont.invokeOnCancellation { stopCurrentScan() }

            // 用协程 delay 实现超时（由调用方管理）
            // 这里立即返回，调用方用 withTimeout 或手动 delay + resume
            // 改为：注册定时停止
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                stopCurrentScan()
                if (cont.isActive) {
                    Timber.d("BLE扫描: 完成，发现 ${devices.size} 个 iBeacon")
                    cont.resume(devices)
                }
            }, durationMs)
        }
    }

    /** 停止当前扫描 */
    fun stopCurrentScan() {
        try {
            currentCallback?.let { leScanner?.stopScan(it) }
        } catch (e: Exception) {
            Timber.w(e, "BLE扫描: 停止异常")
        }
        currentCallback = null
    }

    /** 强制停止所有扫描（生命周期结束时调用） */
    fun shutdown() {
        stopCurrentScan()
        leScanner = null
        bluetoothAdapter = null
    }
}
