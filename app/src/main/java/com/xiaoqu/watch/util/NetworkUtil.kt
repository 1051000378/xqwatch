package com.xiaoqu.watch.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkInfo

/**
 * 网络状态检测工具
 * 对应旧版 systemUtil.js 的 getNetWorkAvailable()
 */
object NetworkUtil {

    /** 网络是否可用 */
    @Suppress("DEPRECATION")
    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork: NetworkInfo? = cm.activeNetworkInfo
        return activeNetwork?.isConnected == true
    }

    /** 是否连接 WiFi */
    @Suppress("DEPRECATION")
    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wifiInfo = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI)
        return wifiInfo?.isConnected == true
    }

    /** 是否连接移动数据（4G） */
    @Suppress("DEPRECATION")
    fun isMobileConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val mobileInfo = cm.getNetworkInfo(ConnectivityManager.TYPE_MOBILE)
        return mobileInfo?.isConnected == true
    }

    /** 获取当前网络类型描述 */
    @Suppress("DEPRECATION")
    fun getNetworkTypeName(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork: NetworkInfo? = cm.activeNetworkInfo
        return when {
            activeNetwork == null || !activeNetwork.isConnected -> "无网络"
            activeNetwork.type == ConnectivityManager.TYPE_WIFI -> "WiFi"
            activeNetwork.type == ConnectivityManager.TYPE_MOBILE -> "移动数据"
            else -> "其他"
        }
    }
}
