package com.xiaoqu.watch.ui.widget

/**
 * iconfont 图标 Unicode 映射
 * 对应旧版 static/style/iconfont.css 中的图标编码
 * 使用方式：TextView.text = IconFont.BLUETOOTH，并设置 typeface 为 iconfont.ttf
 */
object IconFont {
    // ===== 导航栏状态图标 =====
    /** 蓝牙已连接 */
    const val BLUETOOTH = "\ue6da"
    /** 蓝牙未连接 */
    const val BLUETOOTH_OFF = "\ue6db"
    /** 4G 已连接 */
    const val SIGNAL_4G = "\ue6dc"
    /** 4G 未连接 */
    const val SIGNAL_4G_OFF = "\ue6d9"
    /** NFC */
    const val NFC = "\ue6d8"

    // ===== 电量图标（6 级） =====
    /** 电量 0-10% */
    const val BATTERY_10 = "\ue6d0"
    /** 电量 11-20% */
    const val BATTERY_20 = "\ue6cd"
    /** 电量 21-40% */
    const val BATTERY_40 = "\ue6d1"
    /** 电量 41-60% */
    const val BATTERY_60 = "\ue6cc"
    /** 电量 61-99% */
    const val BATTERY_80 = "\ue6cf"
    /** 电量 100% */
    const val BATTERY_100 = "\ue6ce"
    /** 充电中 */
    const val CHARGING = "\ue6ca"
    /** 电量极低 */
    const val BATTERY_LOW = "\ue7a4"

    // ===== 提示弹窗图标 =====
    /** 成功（✓） */
    const val SUCCESS = "\ue600"
    /** 错误（×） */
    const val ERROR = "\ue623"
    /** 警告（!） */
    const val WARNING = "\ue685"
    /** 定位打卡 */
    const val LOCATION = "\ue6c0"

    // ===== 导航图标 =====
    /** 返回 */
    const val BACK = "\ue6bd"

    // ===== 功能图标 =====
    /** 未读消息 */
    const val UNREAD_MESSAGE = "\ue6e3"
    /** 邮件 */
    const val MAIL = "\uebca"
    /** 设置 */
    const val SETTINGS = "\ue8b8"
    /** 硬件信息 */
    const val HARDWARE_INFO = "\ue6c9"
    /** 查看 */
    const val VIEW = "\ue6d2"
    /** 日历/选择时间 */
    const val CALENDAR = "\ue6c4"
    /** 调试模式 */
    const val DEBUG = "\ue6c1"
    /** 蓝牙定位数据 */
    const val BLE_DATA = "\ue6c3"
    /** 蓝牙连接记录 */
    const val BLE_LOG = "\ue6c5"
    /** 蓝牙通信日志 */
    const val BLE_COMM_LOG = "\ue6c7"
    /** 计步数据 */
    const val STEP_DATA = "\ue6c8"
    /** 存储空间 */
    const val STORAGE = "\ue6bf"
    /** 喇叭/声音 */
    const val SOUND = "\ue601"
    /** WiFi */
    const val WIFI = "\ue604"
    /** 账号 */
    const val ACCOUNT = "\ue60d"
    /** 日志 */
    const val LOG = "\ue69a"

    /**
     * 根据电量百分比返回对应的电量图标
     * @param level 电量百分比 0-100
     * @param isCharging 是否充电中
     */
    fun getBatteryIcon(level: Int, isCharging: Boolean): String {
        if (isCharging) return CHARGING
        return when {
            level <= 10 -> BATTERY_10
            level <= 20 -> BATTERY_20
            level <= 40 -> BATTERY_40
            level <= 60 -> BATTERY_60
            level <= 99 -> BATTERY_80
            else -> BATTERY_100
        }
    }
}
