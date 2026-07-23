package com.xiaoqu.watch.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.xiaoqu.watch.BuildConfig
import com.xiaoqu.watch.R
import com.xiaoqu.watch.data.prefs.DevicePrefs
import com.xiaoqu.watch.data.prefs.UserPrefs
import com.xiaoqu.watch.databinding.FragmentHomeBinding
import com.xiaoqu.watch.event.AppEvent
import com.xiaoqu.watch.event.EventBus
import com.xiaoqu.watch.network.ApiResult
import com.xiaoqu.watch.network.api.TaskApi
import com.xiaoqu.watch.network.safeApiCall
import com.xiaoqu.watch.ui.common.BaseFragment
import com.xiaoqu.watch.ui.punch.PunchPanelView
import com.xiaoqu.watch.ui.punch.PunchResult
import com.xiaoqu.watch.ui.punch.PunchViewModel
import com.xiaoqu.watch.ui.widget.StatusBarView
import com.xiaoqu.watch.util.DateUtil
import com.xiaoqu.watch.service.manager.EdgeTtsManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * 首页 Fragment（ViewPager2 容器 + 考勤打卡面板）
 * Page 0 = 设置页，Page 1 = 主页（默认显示）
 * 下拉手势展开打卡面板
 */
@AndroidEntryPoint
class HomeFragment : BaseFragment<FragmentHomeBinding>() {

    @Inject lateinit var devicePrefs: DevicePrefs
    @Inject lateinit var userPrefs: UserPrefs
    @Inject lateinit var eventBus: EventBus
    @Inject lateinit var taskApi: TaskApi
    @Inject lateinit var commonApi: com.xiaoqu.watch.network.api.CommonApi
    @Inject lateinit var bluetoothScanManager: com.xiaoqu.watch.service.manager.BluetoothScanManager
    @Inject lateinit var notificationManager: com.xiaoqu.watch.service.manager.NotificationManager
    @Inject lateinit var vibrationConfigManager: com.xiaoqu.watch.device.sensor.VibrationConfigManager
    @Inject lateinit var edgeTtsManager: EdgeTtsManager

    /** 考勤打卡 ViewModel */
    private val punchViewModel: PunchViewModel by viewModels()

    // ===== 固定状态栏（不随 ViewPager 滑动） =====
    private lateinit var statusBar: StatusBarView

    // ===== 打卡面板 =====
    private lateinit var punchPanel: PunchPanelView

    // ===== 主页 View 引用 =====
    private lateinit var tvClock: TextView
    private lateinit var tvDate: TextView
    private lateinit var tvPoolNum: TextView
    private lateinit var tvPunchNum: TextView
    private lateinit var tvCompleteNum: TextView
    // 红点角标
    private lateinit var dotPool: View
    private lateinit var dotPunch: View
    private lateinit var dotComplete: View
    /** 当前应显示红点的卡片集合（累积，只有显式操作才移除） */
    private val activeDotCards = mutableSetOf<Int>()

    // ===== 设置页 View 引用 =====
    private lateinit var tvAvatarLetter: TextView
    private lateinit var tvUserName: TextView
    private lateinit var tvUserPhone: TextView

    // ===== 调试模式 =====
    private var debugTapCount = 0
    private var lastTapTime = 0L

    // ===== TTS 语音测试 =====

    override fun createBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentHomeBinding {
        return FragmentHomeBinding.inflate(inflater, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 绑定固定状态栏
        statusBar = binding.statusBar

        // 初始化打卡面板
        initPunchPanel()

        // 创建两个页面 View
        val inflater = LayoutInflater.from(requireContext())
        val configPage = inflater.inflate(R.layout.page_config, null)
        val mainPage = inflater.inflate(R.layout.page_main, null)

        // 绑定 View 引用
        bindMainViews(mainPage)
        bindConfigViews(configPage)

        // 设置 ViewPager2
        val adapter = HomePagerAdapter(listOf(configPage, mainPage))
        binding.viewPager.adapter = adapter
        binding.viewPager.setCurrentItem(1, false)

        // 初始化页面数据
        initMainPage()
        initConfigPage()

        // 初始化下拉手势
        initSwipeDownDetector()

        // 启动时钟定时器
        startClockUpdater()

        // 主动获取当前电量
        initBatteryStatus()

        // 先用持久化缓存填充（重启后也不会闪 0）
        val statsPrefs = requireContext().getSharedPreferences("stats_cache", android.content.Context.MODE_PRIVATE)
        val cachedPool = notificationManager.lastStats?.waitForTask ?: statsPrefs.getInt("pool", 0)
        val cachedPunch = notificationManager.lastStats?.treatTask ?: statsPrefs.getInt("punch", 0)
        val cachedComplete = notificationManager.lastStats?.incompleteTask ?: statsPrefs.getInt("complete", 0)
        updateCardNum(tvPoolNum, cachedPool)
        updateCardNum(tvPunchNum, cachedPunch)
        updateCardNum(tvCompleteNum, cachedComplete)

        // 立即开始监听事件（不等 API 返回，避免解绑等关键消息丢失）
        observeEvents()

        // 异步请求最新统计数据
        viewLifecycleOwner.lifecycleScope.launch {
            val result = safeApiCall { taskApi.getStatistics() }
            if (result is ApiResult.Success && result.data != null) {
                val data = result.data
                updateCardNum(tvPoolNum, data.waitForTask)
                updateCardNum(tvPunchNum, data.treatTask)
                updateCardNum(tvCompleteNum, data.incompleteTask)
                notificationManager.lastStats = data
                // 持久化到 SP（重启后可用）
                statsPrefs.edit()
                    .putInt("pool", data.waitForTask)
                    .putInt("punch", data.treatTask)
                    .putInt("complete", data.incompleteTask)
                    .apply()
            }
        }

        // 监听打卡状态
        observePunchState()
    }

    override fun onResume() {
        super.onResume()
        // 检查版本更新（5分钟最小间隔）
        (activity as? com.xiaoqu.watch.app.MainActivity)?.checkForUpdate()

        // 每次回到首页都刷新统计（解决首次绑定后数字为0、从子页返回数据过期的问题）
        if (notificationManager.pendingCount > 0) {
            // 有未读通知 → 刷新统计 + 红点
            fetchStatistics(checkDots = true)
        } else {
            activeDotCards.clear()
            renderDots()
            // 无通知也要刷新数字（首次绑定、任务列表操作后返回等场景）
            fetchStatistics()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // 清理回调，避免泄漏
        (activity as? com.xiaoqu.watch.app.MainActivity)?.let {
            it.onSwipeDown = null
            it.onBackKeyPressed = null
            it.notificationBanner.onClick = null
        }
        // 停止 TTS 播放
        edgeTtsManager.stop()
    }

    // ===== 打卡面板 =====

    /** 初始化打卡面板 */
    private fun initPunchPanel() {
        punchPanel = binding.punchPanel

        // 上班打卡
        punchPanel.onPunchInClick = {
            punchViewModel.startPunch(0)
        }

        // 下班打卡
        punchPanel.onPunchOutClick = {
            punchViewModel.startPunch(1)
        }

        // 撤销打卡（直接执行，成功后 Toast 提示）
        punchPanel.onRevokeClick = {
            punchViewModel.revokePunch()
        }

        // 面板关闭时恢复 ViewPager2 滑动
        punchPanel.onDismiss = {
            binding.viewPager.isUserInputEnabled = true
        }
    }

    /** 监听打卡状态变化 */
    private fun observePunchState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                punchViewModel.uiState.collect { state ->
                    // 更新面板按钮和状态文字
                    punchPanel.updateButtons(state)

                    // 更新 NFC 倒计时
                    punchPanel.updateNfcCountdown(state.nfcCountdown)

                    // 处理打卡结果（一次性事件）
                    state.punchResult?.let { result ->
                        punchViewModel.consumePunchResult()
                        when (result) {
                            PunchResult.SUCCESS -> {
                                Toast.makeText(requireContext(), "打卡成功", Toast.LENGTH_SHORT).show()
                                // 延迟收回面板
                                viewLifecycleOwner.lifecycleScope.launch {
                                    delay(1000)
                                    punchPanel.dismiss()
                                }
                                // 刷新首页统计
                                fetchStatistics()
                            }
                            PunchResult.REVOKE_SUCCESS -> {
                                Toast.makeText(requireContext(), "撤销成功", Toast.LENGTH_SHORT).show()
                            }
                            PunchResult.FAIL -> {
                                Toast.makeText(
                                    requireContext(),
                                    state.errorMessage ?: "操作失败",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            }
        }
    }

    /** 展开打卡面板 */
    private fun showPunchPanel() {
        if (punchPanel.isShowing) return
        // 禁用 ViewPager2 滑动
        binding.viewPager.isUserInputEnabled = false
        // 查询考勤状态
        punchViewModel.fetchAttendance()
        // 展开面板
        punchPanel.show()
    }

    // ===== 下拉手势 =====

    /**
     * 初始化下拉手势检测
     * 在 Activity.dispatchTouchEvent 中检测——触摸事件链最顶层，不会被任何子 View 拦截
     */
    private fun initSwipeDownDetector() {
        val mainActivity = activity as? com.xiaoqu.watch.app.MainActivity ?: return

        // 下拉触发打卡面板
        mainActivity.onSwipeDown = {
            if (binding.viewPager.currentItem == 1 && !punchPanel.isShowing) {
                showPunchPanel()
            }
        }

        // 物理返回键回调：面板已展开时收回面板
        // 注意：主动打卡（批量任务+开锁）由 MainActivity 直接处理，不走这里
        // 考勤打卡只从下拉面��触发
        mainActivity.onBackKeyPressed = {
            if (punchPanel.isShowing) {
                punchPanel.dismiss()
                true // 已处理，不触发主动打卡
            } else {
                false // 未处理，让 MainActivity 触发主动打卡
            }
        }
    }

    // ===== 主页 =====

    /** 绑定主页 View 引用 */
    private fun bindMainViews(page: View) {
        tvClock = page.findViewById(R.id.tvClock)
        tvDate = page.findViewById(R.id.tvDate)
        tvPoolNum = page.findViewById(R.id.tvPoolNum)
        tvPunchNum = page.findViewById(R.id.tvPunchNum)
        tvCompleteNum = page.findViewById(R.id.tvCompleteNum)

        // 红点角标
        dotPool = page.findViewById(R.id.dotPool)
        dotPunch = page.findViewById(R.id.dotPunch)
        dotComplete = page.findViewById(R.id.dotComplete)

        // 快捷区卡片点击 → 标记已查看 + 清对应红点 + 跳转
        page.findViewById<View>(R.id.cardPool)?.setOnClickListener {
            acknowledgeCard(2)
            navigateToTaskList(2)
        }
        page.findViewById<View>(R.id.cardPunch)?.setOnClickListener {
            acknowledgeCard(3)
            navigateToTaskList(3)
        }
        page.findViewById<View>(R.id.cardComplete)?.setOnClickListener {
            acknowledgeCard(4)
            navigateToTaskList(4)
        }
    }

    /** 主动获取当前电量和蓝牙状态（不依赖 EventBus 广播） */
    private fun initBatteryStatus() {
        // 电量
        val batteryIntent = requireContext().registerReceiver(
            null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
        )
        if (batteryIntent != null) {
            val level = batteryIntent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 0)
            val scale = batteryIntent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
            val percent = (level * 100) / scale
            val status = batteryIntent.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                    || status == android.os.BatteryManager.BATTERY_STATUS_FULL
            statusBar.updateBattery(percent, isCharging)
            updateConfigBattery(percent, isCharging)
        }
        // 蓝牙当前状态（解决初始显示不正确的问题）
        val btAdapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
        val btOn = btAdapter?.isEnabled ?: false
        statusBar.updateBluetooth(btOn)

    }

    /** 初始化主页数据 */
    private fun initMainPage() {
        updateClock()
    }

    /** 更新时钟和日期 */
    private fun updateClock() {
        val info = DateUtil.getDateInfo()
        tvClock.text = DateUtil.formatTimeShort()
        tvDate.text = "${info.month}月${info.day}日 ${info.week}"
        // 同步更新打卡面板时钟
        if (punchPanel.isShowing) {
            punchPanel.updateClock()
        }
    }

    /** 每分钟更新时钟（息屏时自动暂停，省电） */
    private fun startClockUpdater() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    updateClock()
                    delay(60_000)
                }
            }
        }
    }

    /**
     * 从 API 获取任务统计数据
     * @param checkDots 是否对比红点（新任务到达时 true）
     */
    private fun fetchStatistics(checkDots: Boolean = false) {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = safeApiCall { taskApi.getStatistics() }
            if (result is ApiResult.Success && result.data != null) {
                val data = result.data

                if (checkDots && notificationManager.pendingCount > 0) {
                    val baseline = notificationManager.preNotificationStats
                    if (baseline != null) {
                        val changed = notificationManager.diffStats(baseline, data)
                        val ack = notificationManager.acknowledgedCards
                        for (status in changed) {
                            if (status !in ack) activeDotCards.add(status)
                            val increment = when (status) {
                                2 -> data.waitForTask - baseline.waitForTask
                                3 -> data.treatTask - baseline.treatTask
                                4 -> data.incompleteTask - baseline.incompleteTask
                                else -> 0
                            }
                            notificationManager.recordCardIncrement(status, increment)
                        }
                    } else {
                        // 无快照（极端情况）→ 所有有值的加红点
                        val ack = notificationManager.acknowledgedCards
                        if (data.waitForTask > 0 && 2 !in ack) activeDotCards.add(2)
                        if (data.treatTask > 0 && 3 !in ack) activeDotCards.add(3)
                        if (data.incompleteTask > 0 && 4 !in ack) activeDotCards.add(4)
                    }
                    renderDots()
                } else {
                    notificationManager.lastStats = data
                }

                // 只在值变化时更新数字（避免刷新闪烁）
                updateCardNum(tvPoolNum, data.waitForTask)
                updateCardNum(tvPunchNum, data.treatTask)
                updateCardNum(tvCompleteNum, data.incompleteTask)
                // 持久化（重启后可用）
                requireContext().getSharedPreferences("stats_cache", android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putInt("pool", data.waitForTask)
                    .putInt("punch", data.treatTask)
                    .putInt("complete", data.incompleteTask)
                    .apply()
            }
        }
    }

    /** 数字有变化时才更新 TextView（避免重复赋值导致闪烁） */
    private fun updateCardNum(tv: android.widget.TextView, value: Int) {
        val newText = value.toString()
        if (tv.text.toString() != newText) {
            tv.text = newText
        }
    }

    // ===== 设置页 =====

    /** 保存 configPage 引用，用于直接填充数据 */
    private lateinit var configPageView: View

    /** 绑定设置页 View 引用并直接填充数据 */
    private fun bindConfigViews(page: View) {
        configPageView = page
        tvAvatarLetter = page.findViewById(R.id.tvAvatarLetter)
        tvUserName = page.findViewById(R.id.tvUserName)
        tvUserPhone = page.findViewById(R.id.tvUserPhone)

        // 头像点击 → 调试模式检测
        page.findViewById<View>(R.id.userBlock)?.setOnClickListener {
            checkDebugMode()
        }
    }

    /** 初始化设置页数据 */
    private fun initConfigPage() {
        // 用户信息
        val userName = userPrefs.userName
        tvAvatarLetter.text = if (userName.isNotEmpty()) userName.first().toString() else "?"
        tvUserName.text = userName
        // 手机号脱敏：138****8000
        val mobile = userPrefs.mobile
        tvUserPhone.text = if (mobile.length >= 7) {
            "${mobile.substring(0, 3)}****${mobile.substring(mobile.length - 4)}"
        } else {
            mobile
        }

        // 设备信息
        configPageView.findViewById<TextView>(R.id.tvModel)?.text =
            "${devicePrefs.brand} ${devicePrefs.model}"
        configPageView.findViewById<TextView>(R.id.tvDeviceName)?.text =
            devicePrefs.bluetoothName.ifEmpty { "未知" }
        configPageView.findViewById<TextView>(R.id.tvOsVersion)?.text =
            "Android ${devicePrefs.osVersion}"
        configPageView.findViewById<TextView>(R.id.tvImei)?.text = run {
            val imei = devicePrefs.imei
            if (imei.length > 6) "${imei.substring(0, 3)}***${imei.substring(imei.length - 3)}"
            else imei
        }
        configPageView.findViewById<TextView>(R.id.tvBluetoothMac)?.text =
            devicePrefs.bluetoothMac.ifEmpty { "未知" }
        configPageView.findViewById<TextView>(R.id.tvAppVersion)?.text =
            "v${BuildConfig.VERSION_NAME}"
        // 蓝牙连接状态和电池 — 动态数据，初始化后通过 EventBus 更新
        updateConfigBluetooth(false)
        updateConfigBattery(0, false)
    }

    /** 更新设置页蓝牙连接状态 */
    private fun updateConfigBluetooth(isConnected: Boolean) {
        if (::configPageView.isInitialized) {
            configPageView.findViewById<TextView>(R.id.tvBluetoothStatus)?.text =
                if (isConnected) "已连接" else "未连接"
        }
    }

    /** 更新设置页电池信息 */
    private fun updateConfigBattery(level: Int, isCharging: Boolean) {
        if (::configPageView.isInitialized) {
            val suffix = if (isCharging) " 充电中" else ""
            configPageView.findViewById<TextView>(R.id.tvBattery)?.text = "${level}%${suffix}"
        }
    }

    /** 上次上报的电量（去抖：电量变化 >=5% 才上报） */
    private var lastReportedPower = -1

    /**
     * 上报设备状态到服务端（电量、蓝牙、NFC）
     * 手机端从此接口获取手表电量
     */
    private fun reportDeviceStatus(power: Int) {
        // 去抖：变化 >=5% 或首次才上报
        if (lastReportedPower >= 0 && kotlin.math.abs(power - lastReportedPower) < 5) return
        lastReportedPower = power

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val params = hashMapOf<String, Any>(
                    "imei" to devicePrefs.imei,
                    "power" to power,
                    "blueStatus" to 1,
                    "nfcStatus" to 1
                )
                com.xiaoqu.watch.network.safeApiCall { commonApi.reportDeviceStatus(params) }
                timber.log.Timber.d("设备状态上报: power=$power")
            } catch (e: Exception) {
                timber.log.Timber.w(e, "设备状态上报失败")
            }
        }
    }

    /** 调试模式：500ms 内连续点击 6 次触发 */
    private fun checkDebugMode() {
        val now = System.currentTimeMillis()
        if (now - lastTapTime > 500) {
            debugTapCount = 1
        } else {
            debugTapCount++
        }
        lastTapTime = now

        if (debugTapCount >= 6) {
            debugTapCount = 0
            Timber.d("TTS 语音测试开始")
            testTts()
        }
    }

    /**
     * Edge TTS 语音测试：通过微软 Edge TTS 合成中文语音
     * 测试内容：调用 Edge TTS API → 接收 MP3 → 播放
     * 结果通过 Logcat 和 Toast 反馈
     */
    private fun testTts() {
        Toast.makeText(requireContext(), "Edge TTS 测试中...", Toast.LENGTH_SHORT).show()
        edgeTtsManager.speak(
            text = "您有3条新任务待处理，请及时查看",
            onError = { msg ->
                Toast.makeText(requireContext(), "TTS 失败: $msg", Toast.LENGTH_LONG).show()
            }
        )
    }

    // ===== 事件监听 =====

    /** 监听 MQTT 和系统状态事件 */
    private fun observeEvents() {
        viewLifecycleOwner.lifecycleScope.launch {
            eventBus.events.collect { event ->
                when (event) {
                    // 电量变化
                    is AppEvent.BatteryChanged -> {
                        statusBar.updateBattery(event.level, event.isCharging)
                        bluetoothScanManager.currentPower = event.level
                        updateConfigBattery(event.level, event.isCharging)
                        reportDeviceStatus(event.level)
                    }
                    // 蓝牙状态变化
                    is AppEvent.BluetoothStateChanged -> {
                        statusBar.updateBluetooth(event.isOn)
                    }
                    // 信号状态变化（仅有/无信号翻转时触发）
                    is AppEvent.SignalChanged -> {
                        if (event.level == 0) {
                            Toast.makeText(requireContext(), "网络信号丢失", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(requireContext(), "网络信号已恢复", Toast.LENGTH_SHORT).show()
                        }
                    }
                    // 蓝牙设备连接/断开 → 更新设置页
                    is AppEvent.BluetoothDeviceConnected -> {
                        updateConfigBluetooth(true)
                    }
                    is AppEvent.BluetoothDeviceDisconnected -> {
                        updateConfigBluetooth(false)
                    }
                    // 新任务到达（由 MainActivity→NotificationManager 处理后发出）
                    is AppEvent.NewTaskArrived -> {
                        Timber.d("首页: 新任务到达 (${event.count} 条)")
                        fetchStatistics(checkDots = true)
                        setupBannerClick()
                    }
                    // NFC 打卡成功后刷新首页统计
                    is AppEvent.HomeRefresh -> {
                        Timber.d("首页: 收到刷新通知")
                        fetchStatistics()
                    }
                    // MQTT 消息
                    is AppEvent.MqttMessageReceived -> {
                        when (event.type) {
                            0 -> {
                                Timber.d("首页: 收到日常动态")
                                fetchStatistics()
                            }
                            // type=3 解绑已移到 MainActivity 处理（Activity 级别，不受 Fragment 生命周期影响）
                            4 -> {
                                // 系统参数变更（蓝牙/NFC 配置）
                                Timber.d("首页: 收到系统参数变更")
                                handleMqttParamsUpdate(event.rawJson)
                            }
                            5 -> {
                                // 上下班状态推送
                                Timber.d("首页: 收到上下班状态推送")
                                handleMqttWorkState(event.rawJson)
                            }
                            7 -> {
                                // 震动方案参数下发
                                Timber.d("首页: 收到震动方案数据")
                                handleMqttShockParams(event.rawJson)
                            }
                            8 -> {
                                // 用户配置下发（震动/语音开关+音量）
                                Timber.d("首页: 收到用户配置")
                                handleMqttUserConfig(event.rawJson)
                            }
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    /**
     * 处理 MQTT type=5 上下班状态推送
     * rawJson 格式: {"messageType":5, "action":0/1, ...}
     * action=0 → 下班（屏幕变暗）
     * action=1 → 上班（屏幕变亮）
     */
    private fun handleMqttWorkState(rawJson: String) {
        try {
            val json = org.json.JSONObject(rawJson)
            val action = json.optInt("action", -1)
            if (action == 0 || action == 1) {
                val isWorking = action == 1
                punchViewModel.handleWorkStateChange(isWorking)
                // 上班 → 启动蓝牙扫描；下班 → 停止蓝牙扫描
                if (isWorking) {
                    bluetoothScanManager.start()
                } else {
                    bluetoothScanManager.stop()
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "解析 MQTT 工作状态消息失败")
        }
    }

    /**
     * 处理 MQTT type=4 系统参数变更
     * 更新 NFC 超时时间 + 蓝牙扫描参数
     */
    private fun handleMqttParamsUpdate(rawJson: String) {
        try {
            val json = org.json.JSONObject(rawJson)
            // NFC 超时
            val nfcOpenTime = json.optInt("nfcOpenTime", -1)
            if (nfcOpenTime > 0) {
                punchViewModel.nfcTimeoutMs = nfcOpenTime * 1000L
                Timber.d("首页: NFC超时更新为 ${nfcOpenTime}s")
            }
            // 蓝牙扫描参数
            val bleParams = com.xiaoqu.watch.data.bluetooth.BleScanParams.fromJson(json)
            bluetoothScanManager.updateParams(bleParams)
            Timber.d("首页: 蓝牙扫描参数已更新")
        } catch (e: Exception) {
            Timber.w(e, "解析 MQTT 参数变更消息失败")
        }
    }

    /** 跳转到任务列表（传 tableStatus 参数） */
    private fun navigateToTaskList(tableStatus: Int) {
        val currentDest = findNavController().currentDestination?.id
        if (currentDest != R.id.homeFragment) return

        val bundle = bundleOf("tableStatus" to tableStatus)
        findNavController().navigate(R.id.action_home_to_taskList, bundle)
    }

    /** 统一渲染红点：以 activeDotCards 为唯一数据源 */
    private fun renderDots() {
        dotPool.visibility = if (2 in activeDotCards) View.VISIBLE else View.GONE
        dotPunch.visibility = if (3 in activeDotCards) View.VISIBLE else View.GONE
        dotComplete.visibility = if (4 in activeDotCards) View.VISIBLE else View.GONE
    }

    /** 标记某个分类已查看：从 activeDotCards 移除 + 通知管理器记录 */
    private fun acknowledgeCard(status: Int) {
        activeDotCards.remove(status)
        notificationManager.acknowledgeCard(status)
        renderDots()
        // 所有红点都点完 → 自动清理（场景7）
        if (activeDotCards.isEmpty() && notificationManager.pendingCount <= 0) {
            notificationManager.consumeAll()
        }
    }

    /**
     * 跳转查看所有新任务（横幅点击用）
     * 1 个任务 → 跳详情；多个 → 跳列表按 taskIds 加载
     */
    private fun navigateToNewTasks() {
        val currentDest = findNavController().currentDestination?.id
        if (currentDest != R.id.homeFragment) return

        val allIds = notificationManager.pendingTaskIds
        if (allIds.isEmpty()) return

        // 统一跳转到任务列表页（单个/多个都走同一页面）
        val bundle = bundleOf(
            "taskIds" to allIds.mapNotNull { it.toLongOrNull() }.toLongArray()
        )
        findNavController().navigate(R.id.action_home_to_taskList, bundle)

        // 清除所有提示（场景3：点横幅查看全部）
        activeDotCards.clear()
        renderDots()
        notificationManager.consumeAll()
    }

    /** 设置通知横幅点击回调 */
    private fun setupBannerClick() {
        val mainActivity = activity as? com.xiaoqu.watch.app.MainActivity ?: return
        mainActivity.notificationBanner.onClick = {
            navigateToNewTasks()
        }
    }

    /**
     * 处理 MQTT type=7 震动方案参数下发
     * 服务端下发所有振动方案参数，覆盖客户端默认值
     */
    private fun handleMqttShockParams(rawJson: String) {
        try {
            val json = org.json.JSONObject(rawJson)
            val shockSet = json.optJSONObject("shockSet")
            if (shockSet != null) {
                vibrationConfigManager.updateShockParams(shockSet)
            }
        } catch (e: Exception) {
            Timber.w(e, "解析 MQTT 震动方案消息失败")
        }
    }

    /**
     * 处理 MQTT type=8 用户配置下发
     * 更新震动开关、语音开关、音量等用户配置
     */
    private fun handleMqttUserConfig(rawJson: String) {
        try {
            vibrationConfigManager.updateUserConfig(org.json.JSONObject(rawJson))
        } catch (e: Exception) {
            Timber.w(e, "解析 MQTT 用户配置消息失败")
        }
    }
}
