package com.xiaoqu.watch.util

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.os.Build
import android.telephony.TelephonyManager
import timber.log.Timber

/**
 * 设备信息工具
 * 对应旧版 deviceInfoUtil.js 的 getDevice()
 */
object DeviceUtil {

    /** 设备品牌 */
    fun getBrand(): String = Build.BRAND

    /** 设备型号 */
    fun getModel(): String = Build.MODEL

    /** 系统版本 */
    fun getOsVersion(): String = Build.VERSION.RELEASE

    /** 设备序列号 */
    @SuppressLint("HardwareIds")
    fun getSerial(): String {
        return try {
            Build.SERIAL ?: ""
        } catch (e: Exception) {
            Timber.w(e, "获取序列号失败")
            ""
        }
    }

    /** 设备 IMEI（需要 READ_PHONE_STATE 权限） */
    @SuppressLint("HardwareIds", "MissingPermission")
    fun getImei(context: Context): String {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            @Suppress("DEPRECATION")
            tm.deviceId ?: ""
        } catch (e: Exception) {
            Timber.w(e, "获取IMEI失败")
            ""
        }
    }

    /** 蓝牙适配器名称 */
    @SuppressLint("HardwareIds")
    fun getBluetoothName(): String {
        return try {
            BluetoothAdapter.getDefaultAdapter()?.name ?: ""
        } catch (e: Exception) {
            Timber.w(e, "获取蓝牙名称失败")
            ""
        }
    }

    /** 蓝牙 MAC 地址 */
    @SuppressLint("HardwareIds")
    fun getBluetoothMac(): String {
        return try {
            BluetoothAdapter.getDefaultAdapter()?.address ?: ""
        } catch (e: Exception) {
            Timber.w(e, "获取蓝牙MAC失败")
            ""
        }
    }

    /** 总内存（MB） */
    fun getTotalMemory(context: Context): Long {
        val memInfo = ActivityManager.MemoryInfo()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.getMemoryInfo(memInfo)
        return memInfo.totalMem / (1024 * 1024)
    }

    /** 可用内存（MB） */
    fun getAvailableMemory(context: Context): Long {
        val memInfo = ActivityManager.MemoryInfo()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.getMemoryInfo(memInfo)
        return memInfo.availMem / (1024 * 1024)
    }

    /**
     * 获取完整设备信息（对应旧版 watchInfo 对象）
     */
    fun getDeviceInfo(context: Context): DeviceInfo {
        return DeviceInfo(
            brand = getBrand(),
            model = getModel(),
            osVersion = getOsVersion(),
            serial = getSerial(),
            imei = getImei(context),
            bluetoothName = getBluetoothName(),
            bluetoothMac = getBluetoothMac(),
            totalMemory = getTotalMemory(context),
            availableMemory = getAvailableMemory(context)
        )
    }

    data class DeviceInfo(
        val brand: String,
        val model: String,
        val osVersion: String,
        val serial: String,
        val imei: String,
        val bluetoothName: String,
        val bluetoothMac: String,
        val totalMemory: Long,
        val availableMemory: Long
    )
}
