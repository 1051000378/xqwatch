package com.xiaoqu.watch.data.prefs

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 设备信息存储（解绑时不清除）
 * 对应旧版 uni.setStorage('watchInfo', {...})
 */
@Singleton
class DevicePrefs @Inject constructor(
    @ApplicationContext context: Context
) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("device_prefs", Context.MODE_PRIVATE)

    var imei: String
        get() = sp.getString(KEY_IMEI, "") ?: ""
        set(value) = sp.edit().putString(KEY_IMEI, value).apply()

    var serial: String
        get() = sp.getString(KEY_SERIAL, "") ?: ""
        set(value) = sp.edit().putString(KEY_SERIAL, value).apply()

    var bluetoothName: String
        get() = sp.getString(KEY_BT_NAME, "") ?: ""
        set(value) = sp.edit().putString(KEY_BT_NAME, value).apply()

    var bluetoothMac: String
        get() = sp.getString(KEY_BT_MAC, "") ?: ""
        set(value) = sp.edit().putString(KEY_BT_MAC, value).apply()

    var brand: String
        get() = sp.getString(KEY_BRAND, "") ?: ""
        set(value) = sp.edit().putString(KEY_BRAND, value).apply()

    var model: String
        get() = sp.getString(KEY_MODEL, "") ?: ""
        set(value) = sp.edit().putString(KEY_MODEL, value).apply()

    var osVersion: String
        get() = sp.getString(KEY_OS_VERSION, "") ?: ""
        set(value) = sp.edit().putString(KEY_OS_VERSION, value).apply()

    var totalMemory: Long
        get() = sp.getLong(KEY_TOTAL_MEMORY, 0)
        set(value) = sp.edit().putLong(KEY_TOTAL_MEMORY, value).apply()

    /** 是否已初始化过设备信息 */
    val isInitialized: Boolean
        get() = imei.isNotEmpty()

    /** 从 DeviceUtil 批量写入设备信息 */
    fun saveDeviceInfo(
        imei: String,
        serial: String,
        bluetoothName: String,
        bluetoothMac: String,
        brand: String,
        model: String,
        osVersion: String,
        totalMemory: Long
    ) {
        sp.edit()
            .putString(KEY_IMEI, imei)
            .putString(KEY_SERIAL, serial)
            .putString(KEY_BT_NAME, bluetoothName)
            .putString(KEY_BT_MAC, bluetoothMac)
            .putString(KEY_BRAND, brand)
            .putString(KEY_MODEL, model)
            .putString(KEY_OS_VERSION, osVersion)
            .putLong(KEY_TOTAL_MEMORY, totalMemory)
            .apply()
    }

    companion object {
        private const val KEY_IMEI = "imei"
        private const val KEY_SERIAL = "serial"
        private const val KEY_BT_NAME = "bluetooth_name"
        private const val KEY_BT_MAC = "bluetooth_mac"
        private const val KEY_BRAND = "brand"
        private const val KEY_MODEL = "model"
        private const val KEY_OS_VERSION = "os_version"
        private const val KEY_TOTAL_MEMORY = "total_memory"
    }
}
