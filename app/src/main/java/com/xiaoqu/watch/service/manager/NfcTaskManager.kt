package com.xiaoqu.watch.service.manager

import com.xiaoqu.watch.device.nfc.NfcController
import com.xiaoqu.watch.device.sensor.VibrationController
import com.xiaoqu.watch.event.AppEvent
import com.xiaoqu.watch.event.EventBus
import com.xiaoqu.watch.network.ApiResult
import com.xiaoqu.watch.network.api.TaskApi
import com.xiaoqu.watch.network.safeApiCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NFC 任务打卡管理器
 *
 * 统一处理三种 NFC 打卡场景：
 * 1. 任务单个打卡（任务详情页"开启打卡"按钮）
 * 2. 主动批量打卡（返回键触发，checkNfcType -> nfcBatchBeginTask）
 * 3. 硬件开锁（返回键触发，checkNfcType -> 根据 status 播放语音）
 *
 * 与 PunchViewModel（考勤打卡）独立，互不干扰。
 * 通过 isScanning + nfcController.isOpen() 防止两者同时操作 NFC。
 */
@Singleton
class NfcTaskManager @Inject constructor(
    private val nfcController: NfcController,
    private val vibrationController: VibrationController,
    private val taskApi: TaskApi,
    private val eventBus: EventBus
) {
    companion object {
        private const val DEFAULT_NFC_TIMEOUT_MS = 20_000L
        private const val PLAN_PUNCH_SUCCESS = 4
        private const val PLAN_PUNCH_FAIL = 7
        private const val PLAN_NFC_OPEN = 8
        private const val PLAN_NFC_CLOSE = 9
        private const val PLAN_OFFLINE = 10
        private const val PLAN_OPEN_FAILED = 11
        private const val PLAN_NO_AUTH = 12
        private const val PLAN_OPENING = 13
    }

    /** NFC 是否正在扫描（供外部互斥检查） */
    @Volatile
    var isScanning = false
        private set

    /** NFC 超时时间（毫秒），通过 MQTT type=4 更新 */
    var nfcTimeoutMs: Long = DEFAULT_NFC_TIMEOUT_MS

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var timeoutJob: Job? = null

    /**
     * 场景 1：任务单个打卡
     */
    fun startTaskPunch(taskId: Long, onResult: (success: Boolean, message: String) -> Unit) {
        if (isScanning || nfcController.isOpen()) {
            Timber.d("NFC任务打卡: NFC 正在使用中，忽略")
            return
        }
        isScanning = true
        Timber.d("NFC任务打卡: 开启单个打卡, taskId=%d", taskId)

        vibrationController.executeByPlanId(PLAN_NFC_OPEN)
        nfcController.open()

        nfcController.startScan { nfcId ->
            Timber.d("NFC任务打卡: 读到卡号 %s", nfcId)
            cancelTimeout()
            nfcController.stopScan()
            nfcController.close()

            scope.launch {
                val params = hashMapOf<String, Any>("id" to taskId, "nfcId" to nfcId)
                val result = safeApiCall { taskApi.nfcToBeginTask(params) }
                when (result) {
                    is ApiResult.Success -> {
                        Timber.d("NFC任务打卡: 打卡成功")
                        vibrationController.executeByPlanId(PLAN_PUNCH_SUCCESS)
                        // 通知列表页刷新
                        eventBus.emit(AppEvent.TaskListRefresh)
                        onResult(true, "打卡成功")
                    }
                    is ApiResult.Error -> {
                        Timber.w("NFC任务打卡: 打卡失败 - %s", result.message)
                        vibrationController.executeByPlanId(PLAN_PUNCH_FAIL)
                        onResult(false, result.message ?: "打卡失败")
                    }
                    is ApiResult.NetworkError -> {
                        Timber.w(result.exception, "NFC任务打卡: 网络异常")
                        vibrationController.executeByPlanId(PLAN_PUNCH_FAIL)
                        onResult(false, "网络异常")
                    }
                }
                isScanning = false
            }
        }

        startTimeout {
            Timber.d("NFC任务打卡: 超时自动关闭")
            closeNfc()
            vibrationController.executeByPlanId(PLAN_NFC_CLOSE)
            onResult(false, "超时")
            isScanning = false
        }
    }

    /**
     * 场景 2+3：主动打卡（返回键触发）
     */
    fun startActivePunch(onResult: (success: Boolean, message: String) -> Unit) {
        if (isScanning || nfcController.isOpen()) {
            Timber.d("NFC主动打卡: NFC 正在使用中，忽略")
            return
        }
        isScanning = true
        Timber.d("NFC主动打卡: 开启（返回键触发）")

        vibrationController.executeByPlanId(PLAN_NFC_OPEN)
        nfcController.open()

        nfcController.startScan { nfcId ->
            Timber.d("NFC主动打卡: 读到卡号 %s", nfcId)
            cancelTimeout()
            nfcController.stopScan()
            nfcController.close()
            vibrationController.executeByPlanId(PLAN_NFC_CLOSE)

            scope.launch {
                handleNfcType(nfcId, onResult)
                isScanning = false
            }
        }

        startTimeout {
            Timber.d("NFC主动打卡: 超时自动关闭")
            closeNfc()
            vibrationController.executeByPlanId(PLAN_NFC_CLOSE)
            onResult(false, "")
            isScanning = false
        }
    }

    /** 取消 NFC 扫描 */
    fun cancel() {
        if (!isScanning) return
        Timber.d("NFC任务: 手动取消")
        cancelTimeout()
        closeNfc()
        vibrationController.executeByPlanId(PLAN_NFC_CLOSE)
        isScanning = false
    }

    /** 判断 NFC 类型并处理 */
    private suspend fun handleNfcType(nfcId: String, onResult: (Boolean, String) -> Unit) {
        val result = safeApiCall { taskApi.checkNfcType(nfcId) }
        when (result) {
            is ApiResult.Success -> {
                val data = result.data
                if (data == null) {
                    onResult(false, "数据异常")
                    return
                }
                if (data.hardwareNfcFlag) {
                    handleHardwareUnlock(data.status, onResult)
                } else {
                    handleBatchPunch(nfcId, onResult)
                }
            }
            is ApiResult.Error -> {
                Timber.w("NFC主动打卡: checkNfcType 失败 - %s", result.message)
                vibrationController.executeByPlanId(PLAN_PUNCH_FAIL)
                onResult(false, result.message ?: "判断失败")
            }
            is ApiResult.NetworkError -> {
                Timber.w(result.exception, "NFC主动打卡: 网络异常")
                vibrationController.executeByPlanId(PLAN_PUNCH_FAIL)
                onResult(false, "网络异常")
            }
        }
    }

    /** 硬件开锁：根据 status 播放对应语音 */
    private fun handleHardwareUnlock(status: Int, onResult: (Boolean, String) -> Unit) {
        Timber.d("NFC主动打卡: 硬件开锁, status=%d", status)
        when (status) {
            0 -> {
                vibrationController.executeByPlanId(PLAN_OPENING)
                onResult(true, "正在开锁")
            }
            1 -> {
                vibrationController.executeByPlanId(PLAN_OFFLINE)
                onResult(false, "设备离线")
            }
            2 -> {
                vibrationController.executeByPlanId(PLAN_OPEN_FAILED)
                onResult(false, "开锁失败")
            }
            3 -> {
                vibrationController.executeByPlanId(PLAN_NO_AUTH)
                onResult(false, "无开锁权限")
            }
            else -> onResult(false, "未知状态")
        }
    }

    /** 批量任务打卡 */
    private suspend fun handleBatchPunch(nfcId: String, onResult: (Boolean, String) -> Unit) {
        Timber.d("NFC主动打卡: 批量打卡, nfcId=%s", nfcId)
        val params = hashMapOf<String, Any>("nfcId" to nfcId)
        val result = safeApiCall { taskApi.nfcBatchBeginTask(params) }
        when (result) {
            is ApiResult.Success -> {
                Timber.d("NFC主动打卡: 批量打卡成功")
                vibrationController.executeByPlanId(PLAN_PUNCH_SUCCESS)
                // 通知首页刷新统计
                eventBus.emit(AppEvent.HomeRefresh)
                onResult(true, "打卡成功")
            }
            is ApiResult.Error -> {
                Timber.w("NFC主动打卡: 批量打卡失败 - %s", result.message)
                vibrationController.executeByPlanId(PLAN_PUNCH_FAIL)
                onResult(false, result.message ?: "打卡失败")
            }
            is ApiResult.NetworkError -> {
                Timber.w(result.exception, "NFC主动打卡: 网络异常")
                vibrationController.executeByPlanId(PLAN_PUNCH_FAIL)
                onResult(false, "网络异常")
            }
        }
    }

    private fun closeNfc() {
        nfcController.stopScan()
        nfcController.close()
    }

    private fun startTimeout(onTimeout: () -> Unit) {
        timeoutJob = scope.launch {
            delay(nfcTimeoutMs)
            onTimeout()
        }
    }

    private fun cancelTimeout() {
        timeoutJob?.cancel()
        timeoutJob = null
    }
}
