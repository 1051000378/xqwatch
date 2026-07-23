package com.xiaoqu.watch.ui.punch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xiaoqu.watch.device.nfc.NfcController
import com.xiaoqu.watch.device.screen.ScreenController
import com.xiaoqu.watch.device.sensor.AccelerometerWakeController
import com.xiaoqu.watch.device.sensor.VibrationController
import com.xiaoqu.watch.network.ApiResult
import com.xiaoqu.watch.network.api.PunchApi
import com.xiaoqu.watch.network.safeApiCall
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * 考勤打卡 ViewModel
 * 管理 NFC 打卡流程、考勤状态查询、撤销打卡
 */
@HiltViewModel
class PunchViewModel @Inject constructor(
    private val punchApi: PunchApi,
    private val nfcController: NfcController,
    private val vibrationController: VibrationController,
    private val screenController: ScreenController,
    private val accelerometerWake: AccelerometerWakeController
) : ViewModel() {

    companion object {
        /** NFC 自动关闭超时（毫秒），可被服务端下发覆盖 */
        private const val DEFAULT_NFC_TIMEOUT_MS = 10_000L
        /** planId 常量 */
        private const val PLAN_PUNCH_SUCCESS = 4
        private const val PLAN_PUNCH_FAIL = 7
        private const val PLAN_NFC_OPEN = 8
        private const val PLAN_NFC_CLOSE = 9
    }

    /** NFC 超时时间（毫秒），可通过 MQTT type=4 更新 */
    var nfcTimeoutMs: Long = DEFAULT_NFC_TIMEOUT_MS

    private val _uiState = MutableStateFlow(PunchUiState())
    val uiState: StateFlow<PunchUiState> = _uiState.asStateFlow()

    /** NFC 超时协程 */
    private var nfcTimeoutJob: Job? = null

    /** 查询当前考勤状态 */
    fun fetchAttendance() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val result = safeApiCall { punchApi.getAttendance() }
            when (result) {
                is ApiResult.Success -> {
                    val data = result.data
                    if (data != null) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                onPunchState = data.onPunchState,
                                offPunchState = data.offPunchState,
                                actualOnTime = data.actualOnTime,
                                actualOffTime = data.actualOffTime
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isLoading = false) }
                    }
                }
                is ApiResult.Error -> {
                    Timber.w("查询考勤状态失败: ${result.message}")
                    _uiState.update { it.copy(isLoading = false) }
                }
                is ApiResult.NetworkError -> {
                    Timber.w(result.exception, "查询考勤状态网络异常")
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    /**
     * 开启 NFC 开始打卡
     * @param punchType 0=上班打卡, 1=下班打卡
     */
    fun startPunch(punchType: Int) {
        // 防重复触发
        if (_uiState.value.isNfcScanning) return

        Timber.d("考勤: 开始NFC打卡, punchType=$punchType")
        _uiState.update { it.copy(isNfcScanning = true, scanningPunchType = punchType) }

        // 加速度计亮屏暂不启用（硬件无陀螺仪），启用后取消注释
        // accelerometerWake.pause()

        // 1. 开启 NFC + 音效
        nfcController.open()
        playFeedback(PLAN_NFC_OPEN)

        // 2. 开始扫描，读到卡号后回调
        nfcController.startScan { nfcId ->
            Timber.d("考勤: NFC读到卡号 $nfcId")
            nfcTimeoutJob?.cancel()
            handleNfcResult(nfcId, punchType)
        }

        // 3. 倒计时 + ��时自动关闭
        nfcTimeoutJob = viewModelScope.launch {
            val totalSeconds = (nfcTimeoutMs / 1000).toInt()
            for (i in totalSeconds downTo 1) {
                _uiState.update { it.copy(nfcCountdown = i) }
                delay(1000)
            }
            Timber.d("考勤: NFC超时自动关闭")
            closeNfc()
            _uiState.update { it.copy(isNfcScanning = false, scanningPunchType = -1, nfcCountdown = 0) }
        }
    }

    /** 取消 NFC 扫描（用户手动取消） */
    fun cancelNfcScan() {
        if (!_uiState.value.isNfcScanning) return
        Timber.d("考勤: 手动取消NFC扫描")
        nfcTimeoutJob?.cancel()
        closeNfc()
        _uiState.update { it.copy(isNfcScanning = false, scanningPunchType = -1) }
    }

    /** NFC 读到卡号后处理 */
    private fun handleNfcResult(nfcId: String, punchType: Int) {
        // 关闭 NFC 硬件（不播关闭音效，成功/失败音效由 API 结果决定）
        nfcController.stopScan()
        nfcController.close()
        // 加速度计亮屏暂不启用，启用后取消注释
        // accelerometerWake.resume()
        // 清除倒计时
        _uiState.update { it.copy(nfcCountdown = 0) }

        // 调用打卡 API
        viewModelScope.launch {
            _uiState.update { it.copy(isNfcScanning = false) }

            val params = hashMapOf<String, Any>(
                "nfcId" to nfcId,
                "punchType" to punchType
            )
            val result = safeApiCall { punchApi.nfcPunch(params) }

            when (result) {
                is ApiResult.Success -> {
                    Timber.d("考勤: 打卡成功")
                    playFeedback(PLAN_PUNCH_SUCCESS)
                    // 刷新考勤状态
                    fetchAttendance()
                    // 通知打卡成功（UI 用于收回面板等）
                    _uiState.update {
                        it.copy(punchResult = PunchResult.SUCCESS, scanningPunchType = -1)
                    }
                    // 屏幕亮度：上班亮、下班暗
                    if (punchType == 1) {
                        screenController.turnOff()
                    } else {
                        screenController.turnOn()
                    }
                }
                is ApiResult.Error -> {
                    Timber.w("考勤: 打卡失败 - ${result.message}")
                    playFeedback(PLAN_PUNCH_FAIL)
                    _uiState.update {
                        it.copy(
                            punchResult = PunchResult.FAIL,
                            errorMessage = result.message,
                            scanningPunchType = -1
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    Timber.w(result.exception, "考勤: 打卡网络异常")
                    playFeedback(PLAN_PUNCH_FAIL)
                    _uiState.update {
                        it.copy(
                            punchResult = PunchResult.FAIL,
                            errorMessage = "网络异常",
                            scanningPunchType = -1
                        )
                    }
                }
            }
        }
    }

    /** 撤销打卡 */
    fun revokePunch() {
        viewModelScope.launch {
            val result = safeApiCall { punchApi.revokePunch(hashMapOf()) }
            when (result) {
                is ApiResult.Success -> {
                    Timber.d("考勤: 撤销打卡成功")
                    playFeedback(PLAN_PUNCH_SUCCESS)
                    // 刷新状态
                    fetchAttendance()
                    // 恢复屏幕亮度
                    screenController.turnOn()
                    _uiState.update { it.copy(punchResult = PunchResult.REVOKE_SUCCESS) }
                }
                is ApiResult.Error -> {
                    Timber.w("考勤: 撤销失败 - ${result.message}")
                    _uiState.update {
                        it.copy(punchResult = PunchResult.FAIL, errorMessage = result.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    Timber.w(result.exception, "考勤: 撤销网络异常")
                    _uiState.update {
                        it.copy(punchResult = PunchResult.FAIL, errorMessage = "网络异常")
                    }
                }
            }
        }
    }

    /** 处理 MQTT 上下班状态变更（type=5） */
    fun handleWorkStateChange(isWorking: Boolean) {
        Timber.d("考勤: MQTT工作状态变更, isWorking=$isWorking")
        if (isWorking) {
            screenController.turnOn()
        } else {
            screenController.turnOff()
        }
        // 刷新考勤状态
        fetchAttendance()
    }

    /** 消费打卡结果（UI 读取后重置） */
    fun consumePunchResult() {
        _uiState.update { it.copy(punchResult = null, errorMessage = null) }
    }

    /** 关闭 NFC 硬件 + 播放关闭音效 */
    private fun closeNfc() {
        nfcController.stopScan()
        nfcController.close()
        playFeedback(PLAN_NFC_CLOSE)
        // 加速度计亮屏暂不启用，启用后取消注释
        // accelerometerWake.resume()
    }

    /** 播放震动+音效反馈（通过 planId，内部处理双层开关+音量） */
    private fun playFeedback(planId: Int) {
        vibrationController.executeByPlanId(planId)
    }

    override fun onCleared() {
        super.onCleared()
        // 清理 NFC 资源
        nfcTimeoutJob?.cancel()
        if (nfcController.isOpen()) {
            nfcController.stopScan()
            nfcController.close()
            // 加速度计亮屏暂不启用，启用后取消注释
            // accelerometerWake.resume()
        }
    }
}

/** 打卡面板 UI 状态 */
data class PunchUiState(
    val isLoading: Boolean = false,
    val onPunchState: Int = 0,
    val offPunchState: Int = 0,
    val actualOnTime: String? = null,
    val actualOffTime: String? = null,
    val isNfcScanning: Boolean = false,
    val scanningPunchType: Int = -1,
    val nfcCountdown: Int = 0,
    val punchResult: PunchResult? = null,
    val errorMessage: String? = null
)

/** 打卡操作结果（一次性事件） */
enum class PunchResult {
    SUCCESS,
    FAIL,
    REVOKE_SUCCESS
}
