package com.xiaoqu.watch.ui.punch

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.xiaoqu.watch.R
import com.xiaoqu.watch.util.DateUtil

/**
 * 考勤打卡面板（嵌入首页，覆盖在 ViewPager2 上方）
 *
 * 交互方式：
 * - 调用 show() 展开面板
 * - 点击遮罩 / 底部指示条收回
 * - 打卡完成后自动收回
 *
 * 按钮显示规则（来自源码分析，已评审修正）：
 * - onPunchState=0 → "上班打卡"
 * - onPunchState=1, offPunchState=0 → "下班打卡" + 状态文字"已上班 HH:MM"
 * - onPunchState=1, offPunchState=1 → "撤销" + "下班打卡" + 状态文字"已下班 HH:MM"
 */
class PunchPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    // 面板内部 View 引用
    private val overlay: View
    private val panelContent: LinearLayout
    private val tvPunchTime: TextView
    private val tvPunchStatus: TextView
    private val tvNfcHint: TextView
    private val btnPunchIn: TextView
    private val btnPunchOut: TextView
    private val btnRevoke: TextView
    private val dismissBar: View

    /** 面板是否正在显示 */
    var isShowing = false
        private set

    /** 按钮点击回调 */
    var onPunchInClick: (() -> Unit)? = null
    var onPunchOutClick: (() -> Unit)? = null
    var onRevokeClick: (() -> Unit)? = null
    /** 面板关闭回调 */
    var onDismiss: (() -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_punch_panel, this, true)
        visibility = GONE

        // 绑定 View
        overlay = findViewById(R.id.overlay)
        panelContent = findViewById(R.id.panelContent)
        tvPunchTime = findViewById(R.id.tvPunchTime)
        tvPunchStatus = findViewById(R.id.tvPunchStatus)
        tvNfcHint = findViewById(R.id.tvNfcHint)
        btnPunchIn = findViewById(R.id.btnPunchIn)
        btnPunchOut = findViewById(R.id.btnPunchOut)
        btnRevoke = findViewById(R.id.btnRevoke)
        dismissBar = findViewById(R.id.dismissBar)

        // 点击遮罩 / 指示条 收回面板
        overlay.setOnClickListener { dismiss() }
        dismissBar.setOnClickListener { dismiss() }

        // 按钮点击
        btnPunchIn.setOnClickListener { onPunchInClick?.invoke() }
        btnPunchOut.setOnClickListener { onPunchOutClick?.invoke() }
        btnRevoke.setOnClickListener { onRevokeClick?.invoke() }
    }

    /** 展开面板 */
    fun show() {
        if (isShowing) return
        isShowing = true
        updateClock()

        visibility = VISIBLE
        panelContent.translationY = -panelContent.height.toFloat().coerceAtLeast(300f)
        panelContent.animate()
            .translationY(0f)
            .setDuration(200)
            .setInterpolator(DecelerateInterpolator())
            .start()

        overlay.alpha = 0f
        overlay.animate().alpha(1f).setDuration(200).start()
    }

    /** 收回面板 */
    fun dismiss() {
        if (!isShowing) return
        isShowing = false

        panelContent.animate()
            .translationY(-panelContent.height.toFloat().coerceAtLeast(300f))
            .setDuration(200)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                visibility = GONE
                tvNfcHint.visibility = GONE
                tvPunchStatus.visibility = GONE
                onDismiss?.invoke()
            }
            .start()

        overlay.animate().alpha(0f).setDuration(200).start()
    }

    /**
     * 更新面板显示状态
     * @param state 考勤状态
     */
    fun updateButtons(state: PunchUiState) {
        val onState = state.onPunchState
        val offState = state.offPunchState

        // 重置按钮
        btnPunchIn.visibility = GONE
        btnPunchOut.visibility = GONE
        btnRevoke.visibility = GONE

        // 重置按钮权重（单按钮时 weight=1，双按钮时撤销0.4+下班0.6）
        when {
            // 未上班打卡 → "上班打卡"
            onState == 0 -> {
                btnPunchIn.visibility = VISIBLE
                setWeight(btnPunchIn, 1f)
                // 无状态文字
                tvPunchStatus.visibility = GONE
            }
            // 已上班，已下班 → "撤销" + "下班打卡"
            onState == 1 && offState == 1 -> {
                btnRevoke.visibility = VISIBLE
                btnPunchOut.visibility = VISIBLE
                setWeight(btnRevoke, 0.4f)
                setWeight(btnPunchOut, 0.6f)
                // 状态：已下班 HH:MM
                tvPunchStatus.visibility = VISIBLE
                tvPunchStatus.text = "已下班 ${state.actualOffTime ?: ""}"
                tvPunchStatus.setTextColor(context.getColor(R.color.text_secondary))
            }
            // 已上班，未下班 → "下班打卡"
            onState == 1 && offState == 0 -> {
                btnPunchOut.visibility = VISIBLE
                setWeight(btnPunchOut, 1f)
                // 状态：已上班 HH:MM
                tvPunchStatus.visibility = VISIBLE
                tvPunchStatus.text = "已上班 ${state.actualOnTime ?: ""}"
                tvPunchStatus.setTextColor(context.getColor(R.color.success))
            }
        }

        // NFC 扫描中
        if (state.isNfcScanning) {
            tvNfcHint.visibility = VISIBLE
            btnPunchIn.isEnabled = false
            btnPunchOut.isEnabled = false
            btnRevoke.isEnabled = false
        } else {
            tvNfcHint.visibility = GONE
            btnPunchIn.isEnabled = true
            btnPunchOut.isEnabled = true
            btnRevoke.isEnabled = true
        }
    }

    /**
     * 更新 NFC 扫描倒计时
     * @param secondsLeft 剩余秒数，-1 表示不显示
     */
    fun updateNfcCountdown(secondsLeft: Int) {
        if (secondsLeft > 0) {
            tvNfcHint.text = "请贴近信标（${secondsLeft}s）"
            tvNfcHint.visibility = VISIBLE
        } else {
            tvNfcHint.visibility = GONE
        }
    }

    /** 更新时钟 */
    fun updateClock() {
        tvPunchTime.text = DateUtil.formatTimeShort()
    }

    /** 设置 View 的 layout_weight */
    private fun setWeight(view: View, weight: Float) {
        val lp = view.layoutParams as LinearLayout.LayoutParams
        lp.weight = weight
        view.layoutParams = lp
    }
}
