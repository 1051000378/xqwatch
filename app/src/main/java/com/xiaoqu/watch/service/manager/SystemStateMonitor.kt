package com.xiaoqu.watch.service.manager

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.telephony.PhoneStateListener
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import com.xiaoqu.watch.event.AppEvent
import com.xiaoqu.watch.event.EventBus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 系统状态监听器
 * 注册 BroadcastReceiver 监听电量、蓝牙状态变化，通过 EventBus 分发事件
 * 息屏时自动停止监听（省电），亮屏时恢复
 *
 * 使用方式：
 * - MainActivity.onCreate 中调用 register()
 * - MainActivity.onDestroy 中调用 unregister()
 */
@Singleton
class SystemStateMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventBus: EventBus
) {
    /** 协程作用域（用于发送事件） */
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** 是否已注册 */
    private var registered = false

    /** 上次信号状态（true=有信号） */
    private var lastHasSignal: Boolean? = null

    /** 信号监听器（只关心有/无信号翻转，Toast 提示用户） */
    private val phoneStateListener = object : PhoneStateListener() {
        @Suppress("DEPRECATION")
        override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
            val hasSignal = signalStrength.level > 0
            if (hasSignal != lastHasSignal) {
                lastHasSignal = hasSignal
                emitEvent(AppEvent.SignalChanged(if (hasSignal) 4 else 0))
            }
        }
    }

    /** 状态广播接收器（电量、蓝牙） */
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                // 电量变化
                Intent.ACTION_BATTERY_CHANGED -> handleBatteryChanged(intent)
                // 蓝牙开关状态变化
                BluetoothAdapter.ACTION_STATE_CHANGED -> handleBluetoothStateChanged(intent)
                // 蓝牙设备连接
                BluetoothDevice.ACTION_ACL_CONNECTED -> handleBluetoothConnected(intent)
                // 蓝牙设备断开
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> handleBluetoothDisconnected(intent)
            }
        }
    }

    /** 屏幕开关广播接收器（控制状态监听的启停） */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> pauseMonitoring()
                Intent.ACTION_SCREEN_ON -> resumeMonitoring()
            }
        }
    }

    /** 状态监听是否活跃 */
    private var monitoring = false

    /** 注册（包含屏幕开关监听 + 启动状态监听） */
    fun register() {
        if (registered) return

        // 注册屏幕开关监听（始终活跃，不受息屏影响）
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        context.registerReceiver(screenReceiver, screenFilter)

        // 启动状态监听
        resumeMonitoring()

        registered = true
        Timber.d("系统状态监听: 已注册")
    }

    /** 取消注册（清理所有监听） */
    fun unregister() {
        if (!registered) return

        pauseMonitoring()
        try {
            context.unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            Timber.w(e, "系统状态监听: 取消屏幕监听异常")
        }

        registered = false
        Timber.d("系统状态监听: 已取消注册")
    }

    /** 启动状态监听（亮屏时调用） */
    private fun resumeMonitoring() {
        if (monitoring) return

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        context.registerReceiver(receiver, filter)

        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        telephony?.listen(phoneStateListener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS)

        monitoring = true
        Timber.d("系统状态监听: 亮屏恢复")
    }

    /** 停止状态监听（息屏时调用） */
    private fun pauseMonitoring() {
        if (!monitoring) return

        try {
            context.unregisterReceiver(receiver)
        } catch (e: Exception) {
            Timber.w(e, "系统状态监听: 停止监听异常")
        }
        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        telephony?.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)

        monitoring = false
        Timber.d("系统状态监听: 息屏暂停")
    }

    /** 上次电量百分比（去抖用） */
    private var lastBatteryPercent = -1
    /** 上次充电状态（去抖用） */
    private var lastIsCharging: Boolean? = null

    /** 处理电量变化广播（去抖：电量或充电状态变化才发事件） */
    private fun handleBatteryChanged(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val percent = (level * 100) / scale

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL

        // 电量和充电状态都没变 → 不发事件
        if (percent == lastBatteryPercent && isCharging == lastIsCharging) return
        lastBatteryPercent = percent
        lastIsCharging = isCharging

        emitEvent(AppEvent.BatteryChanged(percent, isCharging))
    }

    /** 处理蓝牙开关状态变化 */
    private fun handleBluetoothStateChanged(intent: Intent) {
        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
        val isOn = state == BluetoothAdapter.STATE_ON
        Timber.d("系统状态监听: 蓝牙状态 isOn=$isOn")
        emitEvent(AppEvent.BluetoothStateChanged(isOn))
    }

    /** 处理蓝牙设备连接 */
    private fun handleBluetoothConnected(intent: Intent) {
        val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
        val name = device?.name ?: "未知设备"
        Timber.d("系统状态监听: 蓝牙已连接 $name")
        emitEvent(AppEvent.BluetoothDeviceConnected(name))
    }

    /** 处理蓝牙设备断开 */
    private fun handleBluetoothDisconnected(intent: Intent) {
        val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
        val name = device?.name ?: "未知设备"
        Timber.d("系统状态监听: 蓝牙已断开 $name")
        emitEvent(AppEvent.BluetoothDeviceDisconnected(name))
    }

    /** 通过 EventBus 发送事件 */
    private fun emitEvent(event: AppEvent) {
        scope.launch {
            eventBus.emit(event)
        }
    }
}
