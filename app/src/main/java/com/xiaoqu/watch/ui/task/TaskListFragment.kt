package com.xiaoqu.watch.ui.task

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.media.MediaPlayer
import android.os.Bundle
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.xiaoqu.watch.R
import com.xiaoqu.watch.data.task.TaskDetail
import com.xiaoqu.watch.data.task.TaskItem
import com.xiaoqu.watch.databinding.FragmentTaskListBinding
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
import kotlin.math.abs

/**
 * 任务列表页（单任务全屏展示，上下滑切换）
 *
 * 流程（和旧版一致）：
 * 1. queryTaskIds 获取 ID+name 列表
 * 2. lookTaskDetail 获取当前任务完整详情
 * 3. 左滑/右滑切换 taskIndex → 重新获取详情
 * 4. 操作成功 → 刷新详情 → 刷新列表
 */
@AndroidEntryPoint
class TaskListFragment : BaseFragment<FragmentTaskListBinding>() {

    @Inject lateinit var taskApi: TaskApi
    @Inject lateinit var nfcTaskManager: NfcTaskManager
    @Inject lateinit var edgeTtsManager: EdgeTtsManager


    /** 任务 ID 列表（queryTaskIds 返回） */
    private var taskList: List<TaskItem> = emptyList()

    /** 当前任务索引 */
    private var taskIndex = 0

    /** 当前任务详情 */
    private var currentDetail: TaskDetail? = null

    /** 当前状态筛选 */
    private var currentStatus = 2

    /** 通知跳转传入的任务 ID 列表（非空时只显示这些任务） */
    private var filterTaskIds: LongArray? = null

    /** 是否执行过操作（操作后列表为空时自动返回） */
    private var hasActioned = false

    /** 提示弹窗 */
    private lateinit var tipDialog: QuTipDialog

    /** 语音播放器（用户上报任务的语音附件） */
    private var mediaPlayer: MediaPlayer? = null

    /** 手势检测（上下滑切换任务） */
    private lateinit var gestureDetector: GestureDetector

    override fun createBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentTaskListBinding {
        return FragmentTaskListBinding.inflate(inflater, container, false)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 从导航参数获取初始状态
        currentStatus = arguments?.getInt("tableStatus", 2) ?: 2
        filterTaskIds = arguments?.getLongArray("taskIds")

        // 初始化弹窗
        val dialogContainer = requireActivity().findViewById<FrameLayout>(R.id.dialog_container)
        tipDialog = QuTipDialog(dialogContainer)

        // 返回按钮（整个左半边都可点击）
        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        // 左右滑手势（切换任务），严格区分水平/垂直防误触
        gestureDetector = GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dy = e2.y - e1.y
                val dx = e2.x - e1.x
                // 水平幅度必须 > 垂直的 2 倍，且 > 80px，防止斜滑误触
                if (abs(dx) > abs(dy) * 2 && abs(dx) > 80) {
                    if (dx < 0) {
                        nextTask()
                    } else {
                        prevTask()
                    }
                    return true
                }
                return false
            }
        })

        // 给 ScrollView 设置触摸监听
        binding.scrollView.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            false  // 不拦截，让 ScrollView 继续处理滚动
        }

        // TTS 播放按钮
        binding.btnTts.setOnClickListener { toggleTts() }

        // 加载任务列表
        fetchTaskIds()
    }

    override fun onDestroyView() {
        stopVoice()
        edgeTtsManager.stop()
        edgeTtsManager.onComplete = null
        super.onDestroyView()
    }

    // ===== 数据获取 =====

    /** 第一步：获取任务 ID 列表 */
    private fun fetchTaskIds() {
        // 已操作过的刷新不显示 loading（保持当前内容，避免黑屏）
        if (!hasActioned) showLoading()

        // 通知跳转模式
        val ids = filterTaskIds
        if (ids != null) {
            if (ids.isNotEmpty()) {
                taskList = ids.map { TaskItem(id = it) }
                Timber.d("任务列表: 通知模式, ${ids.size} 个任务")
                if (taskIndex >= taskList.size) taskIndex = taskList.size - 1
                fetchCurrentDetail()
            } else if (hasActioned) {
                // 通知模式所有任务操作完毕 → 回首页
                tipDialog.show(
                    status = QuTipDialog.Status.SUCCESS,
                    title = "全部完成",
                    back = true, step = 1, countdown = 2,
                    onBack = {
                        if (isAdded && view != null) {
                            findNavController().popBackStack(R.id.homeFragment, false)
                        }
                    }
                )
            } else {
                showEmpty()
            }
            return
        }

        // 正常流程：按 status 筛选
        viewLifecycleOwner.lifecycleScope.launch {
            val params = hashMapOf<String, Any>("status" to currentStatus)
            val result = safeApiCall { taskApi.getTaskIds(params) }

            when (result) {
                is ApiResult.Success -> {
                    taskList = result.data ?: emptyList()
                    Timber.d("任务列表: status=$currentStatus, count=${taskList.size}")
                    if (taskList.isNotEmpty()) {
                        // 确保 taskIndex 在范围内
                        if (taskIndex >= taskList.size) taskIndex = taskList.size - 1
                        fetchCurrentDetail()
                    } else if (hasActioned) {
                        // 操作后列表为空 → 显示"全部完成"后返回首页
                        tipDialog.show(
                            status = QuTipDialog.Status.SUCCESS,
                            title = "全部完成",
                            back = true, step = 1, countdown = 2,
                            onBack = {
                                if (isAdded && view != null) {
                                    // 直接回到首页（跳过中间可能的导航栈）
                                    findNavController().popBackStack(R.id.homeFragment, false)
                                }
                            }
                        )
                    } else {
                        showEmpty()
                    }
                }
                is ApiResult.Error -> {
                    Timber.w("任务列表: API 错误 ${result.code} ${result.message}")
                    taskList = emptyList()
                    showEmpty()
                }
                is ApiResult.NetworkError -> {
                    Timber.w("任务列表: 网络异常")
                    taskList = emptyList()
                    showEmpty()
                }
            }
        }
    }

    /** 第二步：获取当前任务详情 */
    private fun fetchCurrentDetail() {
        if (taskList.isEmpty()) return
        // 切换任务时停止语音播放
        stopVoice()
        val taskId = taskList[taskIndex].id

        viewLifecycleOwner.lifecycleScope.launch {
            val params = hashMapOf<String, Any>("id" to taskId)
            val result = safeApiCall { taskApi.getTaskDetail(params) }

            when (result) {
                is ApiResult.Success -> {
                    result.data?.let { detail ->
                        currentDetail = detail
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

    // ===== 左右滑切换 =====

    /** 下一个任务（左滑，内容从右滑入） */
    private fun nextTask() {
        if (taskIndex < taskList.size - 1) {
            stopTts() // 切换任务时停止播报
            taskIndex++
            animateSwitch(fromRight = true)
        }
    }

    /** 上一个任务（右滑，内容从左滑入） */
    private fun prevTask() {
        if (taskIndex > 0) {
            stopTts() // 切换任务时停止播报
            taskIndex--
            animateSwitch(fromRight = false)
        }
    }

    /** 切换任务时的滑入动画 */
    private fun animateSwitch(fromRight: Boolean) {
        val content = binding.scrollView
        val screenWidth = content.width.toFloat()
        // 旧内容滑出
        val slideOut = if (fromRight) -screenWidth else screenWidth
        content.animate()
            .translationX(slideOut)
            .alpha(0f)
            .setDuration(120)
            .withEndAction {
                // 加载新数据
                fetchCurrentDetail()
                // 新内容从另一边滑入
                content.translationX = if (fromRight) screenWidth else -screenWidth
                content.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(150)
                    .start()
            }
            .start()
    }

    // ===== UI 显示 =====

    /**
     * 显示任务详情（按原型图V3适老化设计）
     * 按状态显示不同内容布局
     */
    private fun displayDetail(detail: TaskDetail) {
        binding.taskContent.visibility = View.VISIBLE
        binding.tvEmpty.visibility = View.GONE
        binding.loadingWrap.visibility = View.GONE

        // 标题栏：通知模式按任务实际状态显示，正常模式按 currentStatus
        val displayStatus = if (filterTaskIds != null) detail.status else currentStatus
        binding.tvTitle.text = when (displayStatus) {
            2 -> "新任务"
            3 -> "待打卡"
            4 -> "待完成"
            else -> "任务"
        }
        // 页码：正常模式接单池不显示（防挑选），通知模式和其他状态都显示
        if (filterTaskIds == null && currentStatus == 2) {
            binding.tvPageNum.visibility = View.GONE
        } else {
            binding.tvPageNum.visibility = View.VISIBLE
            binding.tvPageNum.text = "${taskIndex + 1}/${taskList.size}"
        }

        // 任务名（始终显示，最大最突出）
        binding.tvTaskName.text = detail.displayName

        // 先隐藏所有可选区域
        binding.tvPosition.visibility = View.GONE
        binding.tvTimeInfo.visibility = View.GONE
        binding.tvPoints.visibility = View.GONE
        binding.picScrollView.visibility = View.GONE
        binding.picContainer.removeAllViews()
        binding.tvNote.visibility = View.GONE
        binding.btnVoice.visibility = View.GONE
        binding.blockGoWhere.visibility = View.GONE
        binding.blockNoScene.visibility = View.GONE
        binding.blockInProgress.visibility = View.GONE
        binding.blockInspect.visibility = View.GONE
        binding.sceneList.removeAllViews()

        // 按状态显示不同内容
        when (detail.status) {
            // ===== 待抢单：展示完整信息帮助决策 =====
            2 -> {
                // 地点
                if (detail.hasPosition) {
                    binding.tvPosition.text = "地点: ${detail.positionText}"
                    binding.tvPosition.visibility = View.VISIBLE
                }
                // 要求/截止时间（只显示一个）
                showDeadline(detail)
                // 接单池不显示积分（防止用户挑肥拣瘦，接单后才能看到积分）
                // 备注/描述
                showNote(detail)
                showVoice(detail)
                showPictures(detail)
            }

            // ===== 待打卡：地点最优先，其他次要 =====
            3 -> {
                if (detail.hasPosition) {
                    // 有场景：地点紧跟任务名，最突出
                    val deadlineText = when {
                        !detail.preFinishTime.isNullOrEmpty() -> "要求: ${detail.preFinishTime}"
                        !detail.expireTime.isNullOrEmpty() -> "截止: ${detail.expireTime}"
                        else -> null
                    }
                    // 地点+时间合到橙色块里，一眼看全
                    binding.tvGoWhereTitle.text = "前往 ${detail.positionText}"
                    binding.blockGoWhere.visibility = View.VISIBLE
                    // 去掉蓝色块（和按钮文字重复），把时间放在橙色块提示文字里
                    val hint = if (deadlineText != null) {
                        "到达后贴近信标打卡 · $deadlineText"
                    } else {
                        "到达后贴近信标打卡"
                    }
                    // 更新橙色块的副文本
                    (binding.blockGoWhere.getChildAt(1) as? android.widget.TextView)?.text = hint
                } else {
                    // 无场景：绿色引导 + 时间
                    showDeadline(detail)
                    binding.blockNoScene.visibility = View.VISIBLE
                }
                // 备注和语音放在指引块后面（次要信息）
                showNote(detail)
                showVoice(detail)
                showPictures(detail)
            }

            // ===== 进行中/待完成：地点+打卡时间+完成指引 =====
            4 -> {
                // 要求/截止时间（只显示一个）
                showDeadline(detail)
                if (detail.taskType == 5) {
                    // ===== 巡检任务：显示场景打卡清单 =====
                    showInspectScenes(detail)
                } else {
                    // ===== 普通任务：地点+打卡时间+完成指引 =====
                    if (detail.hasPosition) {
                        binding.tvPosition.text = "地点: ${detail.positionText}"
                        binding.tvPosition.visibility = View.VISIBLE
                    }
                    showNote(detail)
                    showVoice(detail)
                    showPictures(detail)
                    if (!detail.confirmTime.isNullOrEmpty()) {
                        binding.tvCheckinTime.text = "${detail.confirmTime} 已打卡"
                        binding.tvCheckinTime.visibility = View.VISIBLE
                    }
                    binding.blockInProgress.visibility = View.VISIBLE
                }
            }

            // ===== 其他状态 =====
            else -> {
                if (detail.hasPosition) {
                    binding.tvPosition.text = "地点: ${detail.positionText}"
                    binding.tvPosition.visibility = View.VISIBLE
                }
            }
        }
    }

    /**
     * 显示截止/结束时间（所有状态通用）
     * 优先显示要求完成时间，没有则显示截止时间，只显示一个
     */
    /**
     * 显示要求/截止时间（只显示一个）
     * 优先 preFinishTime，没有则 expireTime
     */
    private fun showDeadline(detail: TaskDetail) {
        val text = when {
            !detail.preFinishTime.isNullOrEmpty() -> "要求: ${detail.preFinishTime}"
            !detail.expireTime.isNullOrEmpty() -> "截止: ${detail.expireTime}"
            else -> null
        }
        if (text != null) {
            binding.tvTimeInfo.text = text
            binding.tvTimeInfo.visibility = View.VISIBLE
        }
    }

    /** 显示备注/描述（content 或 taskRequire） */
    private fun showNote(detail: TaskDetail) {
        val note = when {
            !detail.taskRequire.isNullOrEmpty() -> detail.taskRequire
            detail.content.isNotEmpty() -> detail.content
            else -> null
        }
        if (note != null) {
            binding.tvNote.text = "备注: $note"
            binding.tvNote.visibility = View.VISIBLE
        }
    }

    /**
     * 显示语音播放按钮（用户上报任务 taskType=3/4 可能有语音附件）
     * 点击切换播放/停止，图标和背景跟随状态变化
     */
    private fun showVoice(detail: TaskDetail) {
        if (!detail.hasVoice) return

        val voiceItem = detail.voice!!.first()
        if (voiceItem.url.isEmpty()) return

        // 显示按钮和时长
        binding.tvVoiceDuration.text = "${voiceItem.voiceLength}\u2033"
        binding.btnVoice.visibility = View.VISIBLE
        // 初始化为未播放状态
        updateVoiceUI(false)

        // 点击播放/停止
        binding.btnVoice.setOnClickListener {
            toggleVoice(voiceItem.url)
        }
    }

    /**
     * 显示图片缩略图（用户上报任务 taskType=3/4 可能有图片附件）
     * 横排展示，最多3张，点击查看大图
     */
    /**
     * 显示图片缩略图（用户上报任务可能有图片附件）
     * 横向滚动展示所有图片，点击放大全屏查看
     */
    private fun showPictures(detail: TaskDetail) {
        if (!detail.hasPictures) return

        val pics = detail.uploadPic!!.filter { it.url.isNotEmpty() }
        if (pics.isEmpty()) return

        binding.picScrollView.visibility = View.VISIBLE
        binding.picContainer.removeAllViews()

        val density = resources.displayMetrics.density
        val imgSize = (80 * density).toInt()  // 每张 80dp 正方形
        val gap = (8 * density).toInt()

        for ((index, pic) in pics.withIndex()) {
            val imageView = android.widget.ImageView(requireContext()).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(imgSize, imgSize).apply {
                    if (index > 0) marginStart = gap
                }
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(requireContext().getColor(R.color.card_background))
                isClickable = true
                isFocusable = true
            }
            loadImage(imageView, pic.url)
            // 点击放大全屏查看（传入所有图片和当前索引）
            val idx = index
            val allUrls = pics.map { it.url }
            imageView.setOnClickListener { showFullImage(allUrls, idx) }
            binding.picContainer.addView(imageView)
        }
    }

    /** 全屏查看大图（左右滑切换，点击关闭） */
    private fun showFullImage(urls: List<String>, startIndex: Int) {
        Timber.d("查看大图: index=$startIndex, total=${urls.size}")
        val rootView = requireActivity().window.decorView as ViewGroup
        var currentIndex = startIndex

        val overlay = FrameLayout(requireContext()).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(0xFF000000.toInt())
            isClickable = true
            isFocusable = true
        }

        val imageView = android.widget.ImageView(requireContext()).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }

        // 页码指示（多张图片时显示）
        val tvIndicator = android.widget.TextView(requireContext()).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (20 * resources.displayMetrics.density).toInt()
            }
            setTextColor(0xCCFFFFFF.toInt())
            textSize = 18f
            visibility = if (urls.size > 1) View.VISIBLE else View.GONE
        }

        overlay.addView(imageView)
        overlay.addView(tvIndicator)
        rootView.addView(overlay)

        // 显示当前图片
        fun showAt(index: Int) {
            currentIndex = index
            tvIndicator.text = "${index + 1}/${urls.size}"
            loadImage(imageView, urls[index])
        }
        showAt(startIndex)

        // 手势：左右滑切换，点击关闭
        val detector = GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                rootView.removeView(overlay)
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                if (kotlin.math.abs(dx) > 50) {
                    if (dx < 0 && currentIndex < urls.size - 1) {
                        showAt(currentIndex + 1)  // 左滑下一张
                    } else if (dx > 0 && currentIndex > 0) {
                        showAt(currentIndex - 1)  // 右滑上一张
                    }
                    return true
                }
                return false
            }
        })
        overlay.setOnTouchListener { _, event -> detector.onTouchEvent(event); true }
    }

    /** 异步加载图片到 ImageView（使用 app OkHttp 4.12 + Conscrypt） */
    private fun loadImage(imageView: android.widget.ImageView, url: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val request = okhttp3.Request.Builder().url(url).build()
                    val response = downloadClient.newCall(request).execute()
                    if (response.isSuccessful) {
                        response.body?.byteStream()?.use {
                            android.graphics.BitmapFactory.decodeStream(it)
                        }
                    } else {
                        Timber.w("图片HTTP错误: ${response.code} $url")
                        null
                    }
                }
                bitmap?.let { imageView.setImageBitmap(it) }
            } catch (e: Exception) {
                Timber.w(e, "图片加载失败: $url")
            }
        }
    }

    /** 更新语音按钮的图标和背景 */
    private fun updateVoiceUI(playing: Boolean) {
        if (playing) {
            binding.tvVoiceIcon.text = "\u23F9"  // ⏹ 停止图标
            binding.btnVoice.setBackgroundResource(R.drawable.bg_btn_voice_playing)
        } else {
            binding.tvVoiceIcon.text = "\uD83D\uDD0A"  // 🔊 喇叭图标
            binding.btnVoice.setBackgroundResource(R.drawable.bg_btn_voice)
        }
    }

    /** 播放/停止语音 */
    private fun toggleVoice(url: String) {
        if (mediaPlayer?.isPlaying == true) {
            stopVoice()
        } else {
            stopVoice()  // 清理上一个
            updateVoiceUI(true)
            Timber.d("语音播放: $url")
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    // 先用 OkHttp 下载到缓存（MediaPlayer 内置 HTTP 在部分设备 HTTPS 有问题）
                    val cacheFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        downloadToCache(url)
                    }
                    if (cacheFile == null) {
                        Timber.w("语音下载失败: $url")
                        stopVoice()
                        return@launch
                    }
                    // 从本地文件播放
                    val player = MediaPlayer()
                    player.setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    player.setDataSource(cacheFile.absolutePath)
                    player.setVolume(1.0f, 1.0f)
                    player.setOnCompletionListener { stopVoice() }
                    player.setOnErrorListener { _, what, extra ->
                        Timber.w("语音播放错误: what=$what, extra=$extra")
                        stopVoice()
                        true
                    }
                    player.prepare()
                    mediaPlayer = player
                    player.start()
                    Timber.d("语音开始播放, duration=${player.duration}ms")
                } catch (e: Exception) {
                    Timber.e(e, "语音播放失败: $url")
                    stopVoice()
                }
            }
        }
    }

    /** 用于下载 OSS 资源的 OkHttp 客户端（无拦截器，配合 Conscrypt TLS） */
    private val downloadClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /** 下载音频文件到缓存目录（使用 app OkHttp 4.12 + Conscrypt） */
    private fun downloadToCache(url: String): java.io.File? {
        return try {
            val request = okhttp3.Request.Builder().url(url).build()
            val response = downloadClient.newCall(request).execute()
            if (!response.isSuccessful) {
                Timber.w("语音下载HTTP错误: ${response.code}")
                return null
            }
            // 写入缓存文件
            val fileName = "voice_${url.hashCode()}.mp3"
            val cacheFile = java.io.File(requireContext().cacheDir, fileName)
            response.body?.byteStream()?.use { input ->
                cacheFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            Timber.d("语音下载完成: ${cacheFile.length()} bytes")
            cacheFile
        } catch (e: Exception) {
            Timber.e(e, "语音下载异常")
            null
        }
    }

    /** 停止并释放 MediaPlayer，恢复按钮状态 */
    private fun stopVoice() {
        mediaPlayer?.let {
            if (it.isPlaying) it.stop()
            it.release()
        }
        mediaPlayer = null
        // 恢复未播放状态（页面销毁时 binding 可能已失效）
        if (view != null) {
            updateVoiceUI(false)
        }
    }

    /**
     * 显示巡检场景打卡清单（taskType=5，status=4）
     *
     * 三种视觉层级：
     * - 已打卡：绿色 ● + 场景名 + 打卡时间（确定感）
     * - 下一个待打卡：橙色高亮 ▶ + 大字体（行动引导）
     * - 后续未打卡：灰色 ○ + 小字体（减少干扰）
     */
    private fun showInspectScenes(detail: TaskDetail) {
        val scenes = detail.taskInspectScenes
        if (scenes.isNullOrEmpty()) {
            binding.blockInProgress.visibility = View.VISIBLE
            return
        }

        val checkedCount = scenes.count { it.checked }
        val totalCount = scenes.size

        // 标题：打卡进度 2/5
        binding.tvInspectTitle.text = "打卡进度 $checkedCount/$totalCount"
        binding.blockInspect.visibility = View.VISIBLE

        // 找到第一个未打卡的场景索引（即"下一个"）
        val nextIndex = scenes.indexOfFirst { !it.checked }

        // 动态添加场景行
        binding.sceneList.removeAllViews()
        var nextView: View? = null

        for ((index, scene) in scenes.withIndex()) {
            val tv = android.widget.TextView(requireContext()).apply {
                when {
                    // ===== 已打卡：绿色 + 打卡时间 =====
                    scene.checked -> {
                        val timeStr = if (!scene.checkTime.isNullOrEmpty()) "  ${scene.checkTime}" else ""
                        text = "  \u25CF  ${scene.name}$timeStr"
                        setTextColor(requireContext().getColor(R.color.success))
                        textSize = 26f
                        setPadding(0, 11, 0, 11)
                    }
                    // ===== 下一个待打卡：橙色高亮 + 大字体 =====
                    index == nextIndex -> {
                        text = "  \u25B6  ${scene.name}"  // ▶ 三角箭头
                        setTextColor(requireContext().getColor(R.color.warning))
                        textSize = 32f
                        setTypeface(null, Typeface.BOLD)
                        setPadding(0, 16, 0, 16)
                    }
                    // ===== 后续未打卡：灰色 + 小字体 =====
                    else -> {
                        text = "  \u25CB  ${scene.name}"  // ○ 空心圆
                        setTextColor(requireContext().getColor(R.color.text_secondary))
                        textSize = 24f
                        setPadding(0, 9, 0, 9)
                    }
                }
            }
            binding.sceneList.addView(tv)
            // 记录下一个待打卡的 View，用于自动滚动
            if (index == nextIndex) nextView = tv
        }

        // 自动滚动到当前进度位置（场景多超出屏幕时）
        nextView?.let { target ->
            binding.scrollView.post {
                // 计算目标 View 在 ScrollView 中的位置
                val scrollTo = calculateScrollTarget(target)
                binding.scrollView.smoothScrollTo(0, scrollTo)
            }
        }
    }

    /**
     * 计算目标 View 在 ScrollView 中的滚动位置
     * 将目标 View 滚动到屏幕中间偏上的位置
     */
    private fun calculateScrollTarget(target: View): Int {
        // 累加 target 相对于 ScrollView 内容的 Y 偏移
        var offsetY = 0
        var current: View? = target
        while (current != null && current != binding.scrollView) {
            offsetY += current.top
            current = current.parent as? View
        }
        // 滚动到目标位置偏上 1/3 屏高，让用户能看到上下文
        val screenOffset = binding.scrollView.height / 3
        return (offsetY - screenOffset).coerceAtLeast(0)
    }

    /**
     * 根据 taskType + status 设置底部操作按钮
     *
     * 规则（和旧版一致）：
     * - type 0/1(计划/监控): status2=抢单, status3=打卡, status4=完成
     * - type 2(指派): 无抢单步骤, status3=打卡, status4=完成
     * - type 3/4(上报): status2=抢单, status3=打卡, status4=完成
     * - type 5(巡检): 无抢单, status4=NFC打卡(非完成), 无确认完成
     */
    private fun setupActionButton(detail: TaskDetail) {
        val btn = binding.btnAction
        btn.visibility = View.VISIBLE
        // 重置文字颜色（橙色按钮需要黑色文字，其他白色）
        btn.setTextColor(requireContext().getColor(R.color.text_primary))

        when (detail.taskType) {
            // ===== 巡检任务（type 5）：特殊流程 =====
            5 -> {
                when (detail.status) {
                    4 -> {
                        // 巡检进行中：检查是否所有场景都已打卡
                        val allChecked = detail.taskInspectScenes?.all { it.checked } == true
                        if (allChecked) {
                            // 全部打完 → 灰色禁用
                            btn.text = "已全部打卡"
                            btn.setBackgroundResource(R.drawable.bg_foot_btn_grey)
                            btn.isEnabled = false
                        } else {
                            // 未全部打完 → 开启打卡
                            btn.text = "开启打卡"
                            btn.setBackgroundResource(R.drawable.bg_foot_btn_orange)
                            btn.setTextColor(requireContext().getColor(R.color.background))
                            btn.setOnClickListener { startNfcPunch(detail.id, btn) }
                        }
                    }
                    else -> showBackButton(btn)
                }
            }
            // ===== 指派任务（type 2）：无抢单步骤 =====
            2 -> {
                when (detail.status) {
                    3 -> setupPunchButton(btn, detail)
                    4 -> setupCompleteButton(btn, detail)
                    else -> showBackButton(btn)
                }
            }
            // ===== 计划/监控/上报（type 0/1/3/4）：完整流程 =====
            else -> {
                when (detail.status) {
                    2 -> {
                        // 抢单
                        btn.text = "抢 单"
                        btn.setBackgroundResource(R.drawable.bg_foot_btn_blue)
                        btn.setOnClickListener { doAction("grab", detail.id) }
                    }
                    3 -> setupPunchButton(btn, detail)
                    4 -> setupCompleteButton(btn, detail)
                    else -> showBackButton(btn)
                }
            }
        }
    }

    /** 设置打卡按钮（状态3：根据有无场景决定打卡方式） */
    private fun setupPunchButton(btn: android.widget.TextView, detail: TaskDetail) {
        if (detail.hasPosition) {
            // 有场景 → 橙色「开启打卡」→ NFC
            btn.text = "开启打卡"
            btn.setBackgroundResource(R.drawable.bg_foot_btn_orange)
            btn.setTextColor(requireContext().getColor(R.color.background))
            btn.setOnClickListener { startNfcPunch(detail.id, btn) }
        } else {
            // 无场景 → 绿色「确认打卡」→ 直接确认
            btn.text = "确认打卡"
            btn.setBackgroundResource(R.drawable.bg_foot_btn_green)
            btn.setOnClickListener { doAction("assign", detail.id) }
        }
    }

    /** NFC 任务打卡（有场景打卡 / 巡检打卡） */
    private fun startNfcPunch(taskId: Long, btn: android.widget.TextView) {
        // 切换到扫描状态
        btn.text = "贴近信标..."
        btn.isEnabled = false
        btn.setBackgroundResource(R.drawable.bg_foot_btn_grey)

        nfcTaskManager.startTaskPunch(taskId) { success, message ->
            // NFC 回调可能在 Fragment 销毁后触发，需要安全检查
            if (!isAdded || view == null) return@startTaskPunch

            btn.isEnabled = true
            if (success) {
                tipDialog.show(
                    status = QuTipDialog.Status.SUCCESS,
                    title = "打卡成功"
                )
                // 2 秒后（弹窗消失后）刷新任务详情
                btn.postDelayed({
                    if (isAdded && view != null) fetchCurrentDetail()
                }, 2100)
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

    /** 设置完成任务按钮（状态4） */
    private fun setupCompleteButton(btn: android.widget.TextView, detail: TaskDetail) {
        btn.text = "完成任务"
        btn.setBackgroundResource(R.drawable.bg_foot_btn_green)
        btn.setOnClickListener { doAction("complete", detail.id) }
    }

    /** 显示返回按钮（已完成/其他状态） */
    private fun showBackButton(btn: android.widget.TextView) {
        btn.text = "返 回"
        btn.setBackgroundResource(R.drawable.bg_foot_btn_blue)
        btn.setOnClickListener { findNavController().popBackStack() }
    }

    // ===== 操作 =====

    /** 执行任务操作（抢单/打卡/完成） */
    private fun doAction(action: String, taskId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            val params = hashMapOf<String, Any>("id" to taskId)
            val result = when (action) {
                "grab" -> safeApiCall { taskApi.grabTask(params) }
                "assign" -> safeApiCall { taskApi.assignToBeginTask(params) }
                "complete" -> safeApiCall { taskApi.completeTask(params) }
                else -> return@launch
            }

            val successMsg = when (action) {
                "grab" -> "抢单成功"
                "assign" -> "打卡成功"
                "complete" -> "任务已完成"
                else -> "操作成功"
            }
            val failMsg = when (action) {
                "grab" -> "抢单失败"
                "assign" -> "打卡失败"
                "complete" -> "完成失败"
                else -> "操作失败"
            }

            when (result) {
                is ApiResult.Success -> {
                    Timber.d("任务操作: $successMsg")
                    hasActioned = true
                    // 完成任务后，通知模式下从 ID 列表中移除
                    if (action == "complete" && filterTaskIds != null) {
                        val currentId = taskList.getOrNull(taskIndex)?.id ?: 0L
                        filterTaskIds = filterTaskIds!!.filter { it != currentId }.toLongArray()
                    }
                    // 弹窗 2 秒自动消失，消失后刷新列表
                    tipDialog.show(
                        status = QuTipDialog.Status.SUCCESS,
                        title = successMsg,
                        back = true, step = 1, countdown = 2,
                        onBack = {
                            if (isAdded && view != null) fetchTaskIds()
                        }
                    )
                }
                is ApiResult.Error -> {
                    tipDialog.show(
                        status = QuTipDialog.Status.ERROR,
                        title = failMsg,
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

    // ===== 状态显示 =====

    /** 获取当前状态对应的标题 */
    private fun statusTitle(): String = when (currentStatus) {
        2 -> "新任务"
        3 -> "待打卡"
        4 -> "待完成"
        else -> "任务列表"
    }

    /** 显示 Loading */
    private fun showLoading() {
        binding.taskContent.visibility = View.GONE
        binding.tvEmpty.visibility = View.GONE
        binding.loadingWrap.visibility = View.VISIBLE
        binding.btnAction.visibility = View.GONE
        binding.tvTitle.text = statusTitle()
    }

    /** 显示空状态 */
    private fun showEmpty() {
        binding.taskContent.visibility = View.GONE
        binding.tvEmpty.visibility = View.VISIBLE
        binding.loadingWrap.visibility = View.GONE
        binding.btnAction.visibility = View.GONE
        binding.tvTitle.text = statusTitle()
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
        val detail = currentDetail ?: return

        // 拼接播报文本：有值的字段才读，空字段跳过
        val parts = mutableListOf<String>()
        if (detail.name.isNotBlank()) parts.add("任务：${detail.displayName}")
        if (detail.positionText.isNotBlank()) parts.add("地点：${detail.positionText}")
        if (detail.sendTime.isNotBlank()) parts.add("派单时间：${formatTimeForTts(detail.sendTime)}")
        // 要求完成时间 / 截止时间（优先要求，和页面显示逻辑一致）
        when {
            !detail.preFinishTime.isNullOrEmpty() -> parts.add("要求完成：${formatTimeForTts(detail.preFinishTime!!)}")
            !detail.expireTime.isNullOrEmpty() -> parts.add("截止时间：${formatTimeForTts(detail.expireTime!!)}")
        }
        if (detail.point > 0) parts.add("积分：${detail.point.toInt()}分")
        // 备注：优先 taskRequire，没有则用 content（和页面显示逻辑一致）
        val note = when {
            !detail.taskRequire.isNullOrEmpty() -> detail.taskRequire
            detail.content.isNotEmpty() -> detail.content
            else -> null
        }
        if (!note.isNullOrBlank()) parts.add("备注：$note")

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
            activity?.runOnUiThread { updateTtsButton(playing = false) }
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
     * 无法解析时返回原文
     */
    private fun formatTimeForTts(time: String): String {
        try {
            // 匹配 "MM.dd HH:mm" 格式
            val shortPattern = Regex("""(\d{1,2})\.(\d{1,2})\s+(\d{1,2}):(\d{2})""")
            shortPattern.find(time)?.let { match ->
                val (month, day, hour, minute) = match.destructured
                return "${month.toInt()}月${day.toInt()}日${hour.toInt()}点${minute}分"
            }
            // 匹配 "yyyy-MM-dd HH:mm:ss" 或 "yyyy-MM-dd HH:mm" 格式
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
}
