package com.xiaoqu.watch.ui.common

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.xiaoqu.watch.R
import com.xiaoqu.watch.data.prefs.DevicePrefs
import com.xiaoqu.watch.data.prefs.UserPrefs
import com.xiaoqu.watch.event.AppEvent
import com.xiaoqu.watch.event.EventBus
import com.xiaoqu.watch.network.ApiResult
import com.xiaoqu.watch.network.api.CommonApi
import com.xiaoqu.watch.network.safeApiCall
import com.xiaoqu.watch.service.manager.MqttManager
import com.xiaoqu.watch.util.DeviceUtil
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

/**
 * 启动分发页面
 * 职责：初始化设备信息 → 连接 MQTT → 检查绑定状态 → 导航到首页或绑定页
 * 纯逻辑，无 UI（黑色背景，用户看不到此页面）
 */
@AndroidEntryPoint
class SplashFragment : Fragment() {

    @Inject lateinit var devicePrefs: DevicePrefs
    @Inject lateinit var userPrefs: UserPrefs
    @Inject lateinit var mqttManager: MqttManager
    @Inject lateinit var commonApi: CommonApi
    @Inject lateinit var eventBus: EventBus

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_splash, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 1. 初始化设备信息（首次启动时写入 SP）
        initDevicePrefs()

        // 2. 连接 MQTT + 检查绑定状态 并行执行，等 MQTT 就绪后再导航
        viewLifecycleOwner.lifecycleScope.launch {
            // 并行：MQTT 连接 + API 绑定检查
            mqttManager.connect()

            // 等待 MQTT 连接成功（最多 10 秒），同时检查绑定状态
            val mqttReady = async {
                if (mqttManager.isConnected) return@async true
                withTimeoutOrNull(10_000L) {
                    eventBus.events.first { it is AppEvent.MqttConnected }
                    true
                } ?: false
            }

            val bindResult = async { checkBindStatusAsync() }

            // 等待两者都完成
            val mqttOk = mqttReady.await()
            Timber.d("Splash: MQTT 就绪=$mqttOk")

            // 根据绑定结果导航
            navigateByResult(bindResult.await())
        }
    }

    /** 首次启动时初始化设备信息到 device_prefs */
    private fun initDevicePrefs() {
        if (!devicePrefs.isInitialized) {
            val info = DeviceUtil.getDeviceInfo(requireContext())
            devicePrefs.saveDeviceInfo(
                imei = info.imei, serial = info.serial,
                bluetoothName = info.bluetoothName, bluetoothMac = info.bluetoothMac,
                brand = info.brand, model = info.model,
                osVersion = info.osVersion, totalMemory = info.totalMemory
            )
            Timber.d("Splash: 设备信息已初始化")
        }
    }

    /**
     * 检查绑定状态（挂起函数，返回是否已绑定）
     * 1. 调用 API 获取最新绑定状态
     * 2. 有数据 → 已绑定 → 更新 UserPrefs → 返回 true
     * 3. 无数据 → 未绑定 → 返回 false
     * 4. 网络异常 → 用本地 isBound 兜底
     */
    private suspend fun checkBindStatusAsync(): Boolean {
        val imei = devicePrefs.imei

        // 调用 API 检查绑定状态
        val result = safeApiCall { commonApi.getWatchByImei(imei) }

        return when (result) {
            is ApiResult.Success -> {
                val data = result.data
                if (data != null && data.userId > 0) {
                    Timber.d("Splash: API 返回已绑定 userId=${data.userId}")
                    userPrefs.saveUser(
                        userId = data.userId,
                        mobile = data.mobile,
                        userName = data.userName,
                        headUrl = data.headUrl
                    )
                    true
                } else {
                    Timber.d("Splash: API 返回数据无效，视为未绑定")
                    false
                }
            }
            is ApiResult.Error -> {
                if (result.code == 1) {
                    Timber.d("Splash: API 返回未绑定")
                    false
                } else {
                    Timber.w("Splash: API 错误 code=${result.code}, 用本地状态兜底")
                    userPrefs.isBound
                }
            }
            is ApiResult.NetworkError -> {
                Timber.w("Splash: 网络异常, 用本地状态兜底")
                userPrefs.isBound
            }
        }
    }

    /** 根据绑定结果导航 */
    private fun navigateByResult(isBound: Boolean) {
        if (isBound) {
            navigateToHome()
        } else {
            navigateToBind()
        }
    }

    /** 导航到首页（popUpTo splash 防止返回） */
    private fun navigateToHome() {
        Timber.d("Splash: → HomeFragment")
        findNavController().navigate(
            R.id.action_splash_to_home
        )
    }

    /** 导航到绑定页（popUpTo splash 防止返回） */
    private fun navigateToBind() {
        Timber.d("Splash: → BindFragment")
        findNavController().navigate(
            R.id.action_splash_to_bind
        )
    }
}
