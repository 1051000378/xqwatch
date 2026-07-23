package com.xiaoqu.watch.ui.bind

import android.graphics.Bitmap
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.google.gson.Gson
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.xiaoqu.watch.data.prefs.DevicePrefs
import com.xiaoqu.watch.databinding.FragmentBindBinding
import com.xiaoqu.watch.event.AppEvent
import com.xiaoqu.watch.event.EventBus
import com.xiaoqu.watch.ui.common.BaseFragment
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * 设备绑定页面
 * 两种状态：
 * 1. 二维码展示 — 等待手机 APP 扫码
 * 2. 配对中 — 收到 MQTT 绑定消息后，显示 Loading，API 确认后跳转首页
 */
@AndroidEntryPoint
class BindFragment : BaseFragment<FragmentBindBinding>() {

    @Inject lateinit var devicePrefs: DevicePrefs
    @Inject lateinit var eventBus: EventBus
    @Inject lateinit var gson: Gson
    @Inject lateinit var mqttManager: com.xiaoqu.watch.service.manager.MqttManager

    override fun createBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentBindBinding {
        return FragmentBindBinding.inflate(inflater, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 生成并显示二维码
        generateQrCode()

        // 显示 MQTT 连接状态（调试用）
        showMqttStatus()

        // 绑定消息由 MainActivity 统一处理（Activity 级别，不受 Fragment 生命周期影响）
        // 这里只监听用于显示 Loading 状态
        observeBindEvent()
    }

    /**
     * 生成二维码
     * 编码设备信息 JSON：{bluetoothName, imei, serial, power}
     * 与旧版 codeScanPair.vue 格式一致
     */
    /** 获取当前电量百分比 */
    private fun getCurrentBatteryLevel(): Int {
        val intent = requireContext().registerReceiver(
            null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
        ) ?: return 100
        val level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        return (level * 100) / scale
    }

    private fun generateQrCode() {
        try {
            val qrData = gson.toJson(mapOf(
                "bluetoothName" to devicePrefs.bluetoothName,
                "imei" to devicePrefs.imei,
                "serial" to devicePrefs.serial,
                "power" to getCurrentBatteryLevel()
            ))
            Timber.d("绑定: QR 数据=$qrData")

            // ZXing 生成二维码 Bitmap（缩小静默区，让二维码更大）
            val size = 500
            val hints = hashMapOf<com.google.zxing.EncodeHintType, Any>(
                com.google.zxing.EncodeHintType.MARGIN to 1  // 1格静默区
            )
            val bitMatrix: BitMatrix = MultiFormatWriter().encode(
                qrData, BarcodeFormat.QR_CODE, size, size, hints
            )
            val bitmap = bitMatrixToBitmap(bitMatrix)
            binding.ivQrCode.setImageBitmap(bitmap)

        } catch (e: Exception) {
            Timber.e(e, "绑定: 二维码生成失败")
        }
    }

    /** 将 ZXing BitMatrix 转换为 Bitmap，整体图片加圆角裁剪 */
    private fun bitMatrixToBitmap(matrix: BitMatrix): Bitmap {
        val width = matrix.width
        val height = matrix.height
        // 生成标准二维码 Bitmap
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = if (matrix[x, y]) {
                    0xFF000000.toInt()
                } else {
                    0xFFFFFFFF.toInt()
                }
            }
        }
        val squareBitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)

        // 圆角裁剪（iPhone 风格，12% 圆角）
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(output)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val rect = android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat())
        val radius = width * 0.12f  // 12% 圆角（iPhone 风格）
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(squareBitmap, 0f, 0f, paint)
        squareBitmap.recycle()

        return output
    }

    /**
     * 监听 MQTT 绑定成功消息（messageType=2）
     * 收到后切换到配对中状态 → 存储用户信息 → API 确认 → 导航到首页
     */
    private fun observeBindEvent() {
        viewLifecycleOwner.lifecycleScope.launch {
            eventBus.events.collect { event ->
                if (event is AppEvent.MqttMessageReceived && event.type == 2) {
                    handleBindSuccess(event.rawJson)
                }
            }
        }
    }

    /**
     * 处理绑定成功
     * 1. 切换到配对中 Loading 状态
     * 2. 解析用户信息并存入 UserPrefs
     * 3. 调用 bindWatchConfirm API 确认
     * 4. 导航到首页
     */
    /** 收到绑定消息 → 仅切换 Loading 状态（导航由 MainActivity 统一处理） */
    private fun handleBindSuccess(rawJson: String) {
        Timber.d("绑定: 收到绑定消息，显示 Loading")
        showLoading()
    }

    /** 显示二维码状态 */
    private fun showQrCode() {
        binding.qrWrap.visibility = View.VISIBLE
        binding.loadingWrap.visibility = View.GONE
    }

    /** 显示配对中 Loading 状态 */
    private fun showLoading() {
        binding.qrWrap.visibility = View.GONE
        binding.loadingWrap.visibility = View.VISIBLE
    }

    /**
     * 显示 MQTT 连接状态（调试用）
     * 如果已连接直接显示；否则等待 MqttConnected 事件（最多 8 秒超时）
     */
    private fun showMqttStatus() {
        if (mqttManager.isConnected) {
            // 已连接，直接显示
            showMqttToast(true)
            return
        }

        // MQTT 还在连接中（Splash 刚发起异步连接），等待连接成功事件
        viewLifecycleOwner.lifecycleScope.launch {
            // 先尝试重连（防止 Splash 连接失败的情况）
            mqttManager.connect()

            // 等待 MqttConnected 事件，最多 8 秒
            val connected = kotlinx.coroutines.withTimeoutOrNull(8000L) {
                eventBus.events.first { it is AppEvent.MqttConnected }
                true
            } ?: false

            if (isAdded) {
                showMqttToast(connected)
            }
        }
    }

    /** 显示 MQTT 连接状态 Toast */
    private fun showMqttToast(connected: Boolean) {
        val imei = devicePrefs.imei
        val msg = if (connected) "MQTT已连接 (IMEI=$imei)" else "MQTT未连接! 请检查网络"
        android.widget.Toast.makeText(requireContext(), msg, android.widget.Toast.LENGTH_LONG).show()
        Timber.d("绑定页: $msg")
    }
}
