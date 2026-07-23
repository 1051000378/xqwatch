package com.xiaoqu.watch.event

/**
 * 全局事件定义（替代旧版 uni.$emit/$on 事件总线）
 */
sealed class AppEvent {
    // 任务相关
    data class TaskUpdated(val taskId: Long) : AppEvent()
    data object TaskListRefresh : AppEvent()
    data object HomeRefresh : AppEvent()
    data object NewMessage : AppEvent()
    data object PunchTaskListRefresh : AppEvent()
    data class TabChanged(val index: Int) : AppEvent()
    data class NfcCardRead(val nfcId: String) : AppEvent()

    // 系统相关
    data object DeviceUnbound : AppEvent()
    data object BindSuccess : AppEvent()
    data class WorkStateChanged(val isWorking: Boolean) : AppEvent()

    // 系统状态监听
    data class BatteryChanged(val level: Int, val isCharging: Boolean) : AppEvent()
    data class BluetoothStateChanged(val isOn: Boolean) : AppEvent()
    data class BluetoothDeviceConnected(val deviceName: String) : AppEvent()
    data class BluetoothDeviceDisconnected(val deviceName: String) : AppEvent()
    /** 信号强度变化 (level: 0-4) */
    data class SignalChanged(val level: Int) : AppEvent()

    // 消息通知
    /** 新任务到达（携带任务 ID 列表，横幅+红点用） */
    data class NewTaskArrived(val taskIds: List<String>, val count: Int) : AppEvent()

    // MQTT 相关
    data object MqttConnected : AppEvent()
    data object MqttDisconnected : AppEvent()
    /** MQTT 消息到达，type=messageType，rawJson=原始 JSON 字符串 */
    data class MqttMessageReceived(val type: Int, val rawJson: String) : AppEvent()
}
