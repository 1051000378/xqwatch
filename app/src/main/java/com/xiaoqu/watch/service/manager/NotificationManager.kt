package com.xiaoqu.watch.service.manager

import com.xiaoqu.watch.data.task.TaskStatistics
import com.xiaoqu.watch.device.screen.ScreenController
import com.xiaoqu.watch.device.sensor.VibrationController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 消息通知管理器
 *
 * 职责：
 * - 处理 MQTT type=1 新任务消息（去抖 + 解析任务 ID）
 * - 震动 + 亮屏反馈
 * - 管理未读任务 ID 列表（内存，不持久化）
 * - 对比统计数字变化，确定红点卡片
 */
@Singleton
class NotificationManager @Inject constructor(
    private val vibrationController: VibrationController,
    private val screenController: ScreenController,
    private val eventBus: com.xiaoqu.watch.event.EventBus
) {
    companion object {
        /** 去抖间隔（毫秒） */
        private const val DEBOUNCE_MS = 1000L
        /** 新消息震动方案 */
        private const val PLAN_NEW_MESSAGE = 2
    }

    /** 未读的新任务 ID 列表 */
    private val _pendingTaskIds = mutableListOf<String>()
    val pendingTaskIds: List<String> get() = _pendingTaskIds.toList()

    /** 未读任务数量（扣除已查看分类的增量） */
    val pendingCount: Int get() = (_pendingTaskIds.size - acknowledgedCount).coerceAtLeast(0)

    /** 已查看的卡片（status: 2=接单池, 3=待打卡, 4=待完成） */
    val acknowledgedCards = mutableSetOf<Int>()

    /** 每个分类的新增任务数（从 diffStats 记录） */
    private val _cardIncrements = mutableMapOf<Int, Int>()

    /** 已查看分类的任务总数 */
    private val acknowledgedCount: Int
        get() = acknowledgedCards.sumOf { _cardIncrements[it] ?: 0 }

    /** 上次消息处理时间（去抖用） */
    private var lastMessageTime = 0L

    /** 去抖窗口内暂存的消息（延迟合并处理，不丢弃） */
    private val pendingJsons = mutableListOf<String>()

    /** 去抖延迟任务 */
    private var debounceJob: kotlinx.coroutines.Job? = null

    /** 上次统计数据（对比红点用） */
    var lastStats: TaskStatistics? = null

    /** 通知到达前的统计快照（用于非首页返回后精确 diffStats） */
    var preNotificationStats: TaskStatistics? = null
        private set

    /** 协程作用域 */
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /**
     * 处理 MQTT type=1 新任务消息
     * 去抖策略：1s 窗口内的消息暂存，窗口结束后合并处理（不丢弃）
     * @param rawJson MQTT 消息原始 JSON
     */
    fun onNewTaskMessage(rawJson: String) {
        val now = System.currentTimeMillis()

        if (now - lastMessageTime < DEBOUNCE_MS) {
            // 去抖窗口内 → 暂存，等延迟任务统一处理
            pendingJsons.add(rawJson)
            Timber.d("通知: 去抖暂存 (已暂存 ${pendingJsons.size} 条)")
            return
        }

        // 窗口外 → 立即处理本条 + 启动延迟任务处理后续暂存
        lastMessageTime = now
        processMessage(rawJson)

        // 启动延迟任务：1s 后处理暂存的消息
        debounceJob?.cancel()
        debounceJob = scope.launch {
            kotlinx.coroutines.delay(DEBOUNCE_MS)
            if (pendingJsons.isNotEmpty()) {
                Timber.d("通知: 处理暂存的 ${pendingJsons.size} 条消息")
                val jsons = pendingJsons.toList()
                pendingJsons.clear()
                lastMessageTime = System.currentTimeMillis()
                for (json in jsons) {
                    processMessageSilent(json) // 只加 ID，不重复震动
                }
                // 合并后通知 UI
                scope.launch {
                    eventBus.emit(com.xiaoqu.watch.event.AppEvent.NewTaskArrived(
                        _pendingTaskIds.toList(), _pendingTaskIds.size
                    ))
                }
            }
        }
    }

    /** 处理单条消息（完整：解析+震动+亮屏+事件） */
    private fun processMessage(rawJson: String) {
        val taskIds = parseTaskIds(rawJson)
        if (taskIds.isEmpty()) return

        // 新通知到来 → 清除上一轮的已查看记录（新一轮通知周期开始）
        if (acknowledgedCards.isNotEmpty()) {
            Timber.d("通知: 新通知到来，清除上一轮 ack=${acknowledgedCards}")
            acknowledgedCards.clear()
        }

        // 保存通知到达前的统计快照（只在首次通知时保存，后续累积不覆盖）
        if (preNotificationStats == null) {
            preNotificationStats = lastStats?.copy()
        }

        addTaskIds(taskIds)

        // 震动 + 亮屏（只在首条时触发，暂存的合并后不重复震动）
        vibrationController.executeByPlanId(PLAN_NEW_MESSAGE)
        screenController.turnOn()

        // 通知 HomeFragment 更新红点
        scope.launch {
            eventBus.emit(com.xiaoqu.watch.event.AppEvent.NewTaskArrived(
                _pendingTaskIds.toList(), _pendingTaskIds.size
            ))
        }
    }

    /** 静默处理（只加 ID，不震动不亮屏，用于合并暂存消息） */
    private fun processMessageSilent(rawJson: String) {
        val taskIds = parseTaskIds(rawJson)
        if (taskIds.isEmpty()) return
        addTaskIds(taskIds)
    }

    /** 加入未读列表（去重） */
    private fun addTaskIds(taskIds: List<String>) {
        for (id in taskIds) {
            if (id !in _pendingTaskIds) {
                _pendingTaskIds.add(id)
            }
        }
        Timber.d("通知: 当前未读 ${_pendingTaskIds.size}")
    }

    // notifyUi 已移除，UI 更新改由调用方（HomeFragment）直接处理

    /** 消费所有未读消息（用户点击提示条/横幅查看全部） */
    fun consumeAll() {
        _pendingTaskIds.clear()
        acknowledgedCards.clear()
        _cardIncrements.clear()
        preNotificationStats = null
        Timber.d("通知: 已清空全部未读")
    }

    /** 按 ID 消费（任务完成时） */
    fun consumeByTaskId(taskId: String) {
        _pendingTaskIds.remove(taskId)
        Timber.d("通知: 已消费任务 $taskId, 剩余 ${pendingCount}")
    }

    /**
     * 记录分类增量（从 diffStats 结果调用）
     * @param status 卡片状态（2/3/4）
     * @param increment 该分类新增任务数
     */
    fun recordCardIncrement(status: Int, increment: Int) {
        _cardIncrements[status] = increment
    }

    /**
     * 标记某个分类已查看（用户点击红点卡片）
     * 不从 pendingTaskIds 中删除，而是通过 acknowledgedCount 扣减 pendingCount
     */
    fun acknowledgeCard(status: Int) {
        acknowledgedCards.add(status)
        Timber.d("通知: 已查看分类 $status, 剩余未读 $pendingCount")
    }

    /** 是否还有未查看的分类 */
    fun hasUnacknowledgedCards(): Boolean {
        return _cardIncrements.keys.any { it !in acknowledgedCards }
    }

    /**
     * 对比统计数字变化，返回需要加红点的卡片 tableStatus 集合
     * @param oldStats 旧统计
     * @param newStats 新统计
     * @return 数字增加的 tableStatus 集合（2=接单池, 3=待打卡, 4=待完成）
     */
    fun diffStats(oldStats: TaskStatistics?, newStats: TaskStatistics): Set<Int> {
        if (oldStats == null) return emptySet()
        val result = mutableSetOf<Int>()
        if (newStats.waitForTask > oldStats.waitForTask) result.add(2)
        if (newStats.treatTask > oldStats.treatTask) result.add(3)
        if (newStats.incompleteTask > oldStats.incompleteTask) result.add(4)
        return result
    }

    /**
     * 从 MQTT JSON 中解析任务 ID 列表
     * 消息格式待实际验证，先按旧版推断（消息对象含 id 字段或 taskArr 数组）
     */
    private fun parseTaskIds(rawJson: String): List<String> {
        return try {
            val json = JSONObject(rawJson)

            // 尝试方式1：消息本身就是一个任务（含 id 字段）
            val directId = json.optString("id", "")
            if (directId.isNotEmpty()) {
                return listOf(directId)
            }

            // 尝试方式2：消息含 taskArr 数组
            val taskArr = json.optJSONArray("taskArr")
            if (taskArr != null) {
                val ids = mutableListOf<String>()
                for (i in 0 until taskArr.length()) {
                    val taskId = taskArr.optJSONObject(i)?.optString("id", "") ?: ""
                    if (taskId.isNotEmpty()) ids.add(taskId)
                }
                return ids
            }

            // 尝试方式3：消息含 data 数组
            val dataArr = json.optJSONArray("data")
            if (dataArr != null) {
                val ids = mutableListOf<String>()
                for (i in 0 until dataArr.length()) {
                    val taskId = dataArr.optJSONObject(i)?.optString("id", "") ?: ""
                    if (taskId.isNotEmpty()) ids.add(taskId)
                }
                return ids
            }

            emptyList()
        } catch (e: Exception) {
            Timber.w(e, "通知: 解析任务 ID 失败")
            emptyList()
        }
    }
}
