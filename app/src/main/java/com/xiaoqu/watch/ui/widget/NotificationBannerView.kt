package com.xiaoqu.watch.ui.widget

import android.content.Context
import android.os.CountDownTimer
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.xiaoqu.watch.R
import timber.log.Timber

/**
 * 通知横幅（Activity 层，所有页面之上）
 *
 * 功能：
 * - 从顶部滑入显示"有 N 条新任务"
 * - 10s 倒计时自动收起
 * - 点击触发回调
 * - 新消息到达时更新数字并重置倒计时
 */
class NotificationBannerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    companion object {
        /** 自动收起倒计时（秒） */
        private const val COUNTDOWN_SECONDS = 10
        /** 动画时长（毫秒） */
        private const val ANIM_DURATION = 250L
    }

    private val tvBannerText: TextView
    private val tvBannerHint: TextView

    /** 横幅是否正在显示 */
    var isShowing = false
        private set

    /** 点击回调 */
    var onClick: (() -> Unit)? = null

    /** 倒计时器 */
    private var countDownTimer: CountDownTimer? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_notification_banner, this, true)
        visibility = GONE

        tvBannerText = findViewById(R.id.tvBannerText)
        tvBannerHint = findViewById(R.id.tvBannerHint)

        // 点击横幅
        setOnClickListener {
            onClick?.invoke()
            dismiss()
        }
    }

    /**
     * 显示横幅
     * @param count 新任务数量
     */
    fun show(count: Int) {
        if (count <= 0) return

        // 更新文字
        tvBannerText.text = "有 ${count} 条新任务"

        if (isShowing) {
            // 已显示 → 只更新数字和重置倒计时
            resetCountdown()
            Timber.d("通知横幅: 更新数字为 $count")
            return
        }

        // 首次显示：滑入动画
        isShowing = true
        visibility = VISIBLE
        translationY = -height.toFloat().coerceAtLeast(100f)
        animate()
            .translationY(0f)
            .setDuration(ANIM_DURATION)
            .setInterpolator(DecelerateInterpolator())
            .start()

        // 启动倒计时
        resetCountdown()
        Timber.d("通知横幅: 显示 (${count} 条新任务)")
    }

    /** 收起横幅 */
    fun dismiss() {
        if (!isShowing) return
        isShowing = false

        // 取消倒计时
        countDownTimer?.cancel()
        countDownTimer = null

        // 滑出动画
        animate()
            .translationY(-height.toFloat().coerceAtLeast(100f))
            .setDuration(ANIM_DURATION)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                visibility = GONE
            }
            .start()

        Timber.d("通知横幅: 收起")
    }

    /** 重置倒计时（新消息到达或首次显示） */
    private fun resetCountdown() {
        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(
            COUNTDOWN_SECONDS * 1000L, 1000L
        ) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = (millisUntilFinished / 1000) + 1
                tvBannerHint.text = "点击查看 · ${seconds}s"
            }

            override fun onFinish() {
                dismiss()
            }
        }.start()
    }

    /** 清理资源 */
    fun destroy() {
        countDownTimer?.cancel()
        countDownTimer = null
    }
}
