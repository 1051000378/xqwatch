package com.xiaoqu.watch.ui.task

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.xiaoqu.watch.R
import com.xiaoqu.watch.data.task.TaskDetail
import com.xiaoqu.watch.databinding.FragmentTaskDetailBinding
import com.xiaoqu.watch.network.ApiResult
import com.xiaoqu.watch.network.api.TaskApi
import com.xiaoqu.watch.network.safeApiCall
import com.xiaoqu.watch.service.manager.EdgeTtsManager
import com.xiaoqu.watch.service.manager.NfcTaskManager
import com.xiaoqu.watch.ui.common.BaseFragment
import com.xiaoqu.watch.ui.widget.QuTipDialog
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * 任务详情页
 * 显示任务信息 + 底部固定操作按钮（按状态不同显示不同操作）
 */
@AndroidEntryPoint
class TaskDetailFragment : BaseFragment<FragmentTaskDetailBinding>() {

    @Inject lateinit var taskApi: TaskApi
    @Inject lateinit var nfcTaskManager: NfcTaskManager
    @Inject lateinit var edgeTtsManager: EdgeTtsManager

    /** 当前任务数据 */
    private var taskDetail: TaskDetail? = null

    /** 提示弹窗 */
    private lateinit var tipDialog: QuTipDialog

    override fun createBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentTaskDetailBinding {
        return FragmentTaskDetailBinding.inflate(inflater, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 初始化弹窗
        val dialogContainer = requireActivity().findViewById<FrameLayout>(R.id.dialog_container)
        tipDialog = QuTipDialog(dialogContainer)

        // 返回按钮
        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        // TTS 播放按钮
        binding.btnTts.setOnClickListener { toggleTts() }

        // 从导航参数获取任务 ID
        val taskId = arguments?.getLong("taskId", 0) ?: 0
        if (taskId > 0) {
            fetchDetail(taskId)
        }
    }

    /** 获取任务详情 */
    private fun fetchDetail(taskId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            val params = hashMapOf<String, Any>("id" to taskId)
            val result = safeApiCall { taskApi.getTaskDetail(params) }
            when (result) {
                is ApiResult.Success -> {
                    result.data?.let { detail ->
                        // 巡检任务跳转到列表页（列表页有完整的场景清单支持）
                        if (detail.taskType == 5) {
                            val bundle = androidx.core.os.bundleOf("tableStatus" to detail.status)
                            findNavController().navigate(R.id.action_home_to_taskList, bundle)
                            return@let
                        }
                        taskDetail = detail
                        displayDetail(detail)
                        setupActionButton(detail)
                    }
                }
                is ApiResult.Error -> {
                    Timber.w("任务详情: API 错误 ${result.code}")
                }
                is ApiResult.NetworkError -> {
                    Timber.w("任务详情: 网络异常")
                }
            }
        }
    }

    /** 展示任务信息 */
    private fun displayDetail(detail: TaskDetail) {
        binding.tvTaskName.text = detail.displayName
        binding.tvTaskNo.text = detail.no
        binding.tvPosition.text = detail.positionText.ifEmpty { "无" }
        binding.tvPoints.text = detail.pointText
        binding.tvTime.text = detail.sendTime

        // 状态标签
        when (detail.status) {
            2 -> binding.tvStatus.text = "待抢单"
            3 -> binding.tvStatus.text = "待打卡"
            4 -> binding.tvStatus.text = "进行中"
            else -> binding.tvStatus.text = "已完成"
        }

        // 提示条（待打卡+有场景时显示）
        if (detail.status == 3 && detail.hasPosition) {
            binding.tvHint.visibility = View.VISIBLE
        }
    }

    /** 根据任务状态设置底部操作按钮 */
    private fun setupActionButton(detail: TaskDetail) {
        val btn = binding.btnAction
        when (detail.status) {
            // 待抢单 → 蓝色「抢 单」
            2 -> {
                btn.text = "抢 单"
                btn.setBackgroundResource(R.drawable.bg_foot_btn_blue)
                btn.setOnClickListener { doGrabTask(detail.id) }
            }
            // 待打卡
            3 -> {
                if (detail.hasPosition) {
                    // 有场景 → 橙色「开启打卡」（NFC 任务打卡）
                    btn.text = "开启打卡"
                    btn.setBackgroundResource(R.drawable.bg_foot_btn_orange)
                    btn.setTextColor(requireContext().getColor(R.color.background))
                    btn.setOnClickListener {
                        startNfcTaskPunch(detail.id)
                    }
                } else {
                    // 无场景 → 绿色「确认打卡」
                    btn.text = "确认打卡"
                    btn.setBackgroundResource(R.drawable.bg_foot_btn_green)
                    btn.setOnClickListener { doAssignBeginTask(detail.id) }
                }
            }
            // 进行中 → 绿色「确认完成」
            4 -> {
                btn.text = "确认完成"
                btn.setBackgroundResource(R.drawable.bg_foot_btn_green)
                btn.setOnClickListener { doCompleteTask(detail.id) }
            }
            // 已完成 → 隐藏按钮
            else -> {
                btn.visibility = View.GONE
            }
        }
    }

    /** 抢单操作 */
    private fun doGrabTask(taskId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            val params = hashMapOf<String, Any>("id" to taskId)
            val result = safeApiCall { taskApi.grabTask(params) }
            when (result) {
                is ApiResult.Success -> {
                    Timber.d("任务详情: 抢单成功")
                    tipDialog.show(
                        status = QuTipDialog.Status.SUCCESS,
                        title = "抢单成功",
                        back = true, step = 1, countdown = 2,
                        onBack = { findNavController().popBackStack() }
                    )
                }
                is ApiResult.Error -> {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = "抢单失败",
                        desc = result.message,
                        back = true, step = 0, countdown = 3
                    )
                }
                is ApiResult.NetworkError -> {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = "网络异常",
                        back = true, step = 0, countdown = 3
                    )
                }
            }
        }
    }

    /** 无场景打卡操作 */
    private fun doAssignBeginTask(taskId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            val params = hashMapOf<String, Any>("id" to taskId)
            val result = safeApiCall { taskApi.assignToBeginTask(params) }
            when (result) {
                is ApiResult.Success -> {
                    Timber.d("任务详情: 打卡成功")
                    tipDialog.show(
                        status = QuTipDialog.Status.SUCCESS,
                        title = "打卡成功",
                        back = true, step = 1, countdown = 2,
                        onBack = { findNavController().popBackStack() }
                    )
                }
                is ApiResult.Error -> {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = "打卡失败",
                        desc = result.message,
                        back = true, step = 0, countdown = 3
                    )
                }
                is ApiResult.NetworkError -> {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = "网络异常",
                        back = true, step = 0, countdown = 3
                    )
                }
            }
        }
    }

    /** NFC 任务打卡（有场景打卡） */
    private fun startNfcTaskPunch(taskId: Long) {
        val btn = binding.btnAction
        // 切换到扫描状态
        btn.text = "贴近信标..."
        btn.isEnabled = false
        btn.setBackgroundResource(R.drawable.bg_foot_btn_grey)

        nfcTaskManager.startTaskPunch(taskId) { success, message ->
            if (success) {
                tipDialog.show(
                    status = QuTipDialog.Status.SUCCESS,
                    title = "打卡成功",
                    step = 1,
                    onBack = { findNavController().popBackStack() }
                )
            } else {
                if (message != "超时") {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = "打卡失败",
                        desc = message
                    )
                }
                // 恢复按钮（可重试）
                btn.text = "开启打卡"
                btn.isEnabled = true
                btn.setBackgroundResource(R.drawable.bg_foot_btn_orange)
            }
        }
    }

    /** 确认完成操作 */
    private fun doCompleteTask(taskId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            val params = hashMapOf<String, Any>("id" to taskId)
            val result = safeApiCall { taskApi.completeTask(params) }
            when (result) {
                is ApiResult.Success -> {
                    Timber.d("任务详情: 完成成功")
                    tipDialog.show(
                        status = QuTipDialog.Status.SUCCESS,
                        title = "任务已完成",
                        back = true, step = 1, countdown = 2,
                        onBack = { findNavController().popBackStack() }
                    )
                }
                is ApiResult.Error -> {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = "操作失败",
                        desc = result.message,
                        back = true, step = 0, countdown = 3
                    )
                }
                is ApiResult.NetworkError -> {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = "网络异常",
                        back = true, step = 0, countdown = 3
                    )
                }
            }
        }
    }

    // ===== TTS 语音播报 =====

    /** 切换播放/停止 */
    private fun toggleTts() {
        if (edgeTtsManager.isPlaying) {
            stopTts()
        } else {
            startTts()
        }
    }

    /** 开始播报当前任务内容 */
    private fun startTts() {
        val detail = taskDetail ?: return

        // 拼接播报文本：有值的字段才读，空字段跳过
        val parts = mutableListOf<String>()
        if (detail.name.isNotBlank()) parts.add("任务：${detail.displayName}")
        if (detail.positionText.isNotBlank()) parts.add("地点：${detail.positionText}")
        if (detail.sendTime.isNotBlank()) parts.add("派单时间：${formatTimeForTts(detail.sendTime)}")
        when {
            !detail.preFinishTime.isNullOrEmpty() -> parts.add("要求完成：${formatTimeForTts(detail.preFinishTime!!)}")
            !detail.expireTime.isNullOrEmpty() -> parts.add("截止时间：${formatTimeForTts(detail.expireTime!!)}")
        }
        if (detail.point > 0) parts.add("积分：${detail.point.toInt()}分")
        if (detail.content.isNotBlank()) parts.add("备注：${detail.content}")

        if (parts.isEmpty()) return

        val text = parts.joinToString("，")
        Timber.d("TTS 播报: $text")

        // 更新按钮状态为播放中
        updateTtsButton(playing = true)

        // 播放完成回调：恢复按钮
        edgeTtsManager.onComplete = {
            activity?.runOnUiThread { updateTtsButton(playing = false) }
        }

        edgeTtsManager.speak(text) { errorMsg ->
            Timber.w("TTS 播报失败: $errorMsg")
            updateTtsButton(playing = false)
        }
    }

    /** 停止播报 */
    private fun stopTts() {
        edgeTtsManager.stop()
        updateTtsButton(playing = false)
    }

    /**
     * 将时间字符串转为适合朗读的中文格式
     * "04.28 09:10" → "4月28日9点10分"
     * "2026-04-28 09:10:00" → "4月28日9点10分"
     */
    private fun formatTimeForTts(time: String): String {
        try {
            val shortPattern = Regex("""(\d{1,2})\.(\d{1,2})\s+(\d{1,2}):(\d{2})""")
            shortPattern.find(time)?.let { match ->
                val (month, day, hour, minute) = match.destructured
                return "${month.toInt()}月${day.toInt()}日${hour.toInt()}点${minute}分"
            }
            val longPattern = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})\s+(\d{1,2}):(\d{2})""")
            longPattern.find(time)?.let { match ->
                val (_, month, day, hour, minute) = match.destructured
                return "${month.toInt()}月${day.toInt()}日${hour.toInt()}点${minute}分"
            }
        } catch (_: Exception) { }
        return time
    }

    /** 更新 TTS 按钮的 UI 状态 */
    private fun updateTtsButton(playing: Boolean) {
        binding.btnTts.setImageResource(
            if (playing) R.drawable.ic_speaker_stop else R.drawable.ic_speaker
        )
        binding.btnTts.setBackgroundResource(
            if (playing) R.drawable.bg_tts_button_active else R.drawable.bg_tts_button
        )
    }

    override fun onDestroyView() {
        // 离开页面自动停止播放
        edgeTtsManager.stop()
        edgeTtsManager.onComplete = null
        super.onDestroyView()
    }
}
