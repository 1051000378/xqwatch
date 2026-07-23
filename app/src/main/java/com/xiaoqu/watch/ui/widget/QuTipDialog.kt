package com.xiaoqu.watch.ui.widget

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.graphics.Typeface
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import com.xiaoqu.watch.R

/**
 * 提示弹窗（优化版）
 *
 * 显示状态图标（成功/警告/错误）+ 标题 + 可选描述
 * 带淡入+缩放动画，自动倒计时关闭
 *
 * 使用方式：
 * ```
 * // 简洁模式：1.5 秒后自动消失
 * tip.show(status = SUCCESS, title = "打卡成功")
 *
 * // 带返回：1.5 秒后自动消失并执行回调
 * tip.show(status = SUCCESS, title = "打卡成功",
 *     step = 1, onBack = { popBackStack() })
 *
 * // 带描述 + 倒计时文字
 * tip.show(status = ERROR, title = "打卡失败", desc = "网络异常",
 *     showCountdown = true, countdown = 3)
 * ```
 */
class QuTipDialog(
    private val container: FrameLayout
) {
    /** 提示状态类型 */
    enum class Status { SUCCESS, WARNING, ERROR, LOCATION }

    private var tipView: View? = null
    private var timer: CountDownTimer? = null

    /**
     * 显示提示弹窗
     * @param status 状态类型
     * @param title 标题文字
     * @param desc 描述文字（可选，不传则不显示）
     * @param back 是否自动倒计时关闭（默认 true）
     * @param step 倒计时结束后行为：0=只关闭，>0=触发 onBack 回调
     * @param countdown 倒计时秒数（默认 2 秒）
     * @param showCountdown 是否显示倒计时文字（默认 false，更简洁）
     * @param onBack 返回回调（step > 0 时触发）
     */
    fun show(
        status: Status,
        title: String,
        desc: String? = null,
        back: Boolean = true,
        step: Int = 0,
        countdown: Int = 2,
        showCountdown: Boolean = false,
        onBack: (() -> Unit)? = null
    ) {
        // 先移除旧弹窗
        dismiss()

        // 加载布局
        val view = LayoutInflater.from(container.context)
            .inflate(R.layout.dialog_tip, container, false)
        tipView = view

        // 加载 iconfont 字体
        val typeface = Typeface.createFromAsset(container.context.assets, "font/iconfont.ttf")

        // 设置圆形背景和图标
        val iconBg = view.findViewById<View>(R.id.tipIconBg)
        val iconView = view.findViewById<TextView>(R.id.tipIcon)
        iconView.typeface = typeface
        when (status) {
            Status.SUCCESS -> {
                iconBg.setBackgroundResource(R.drawable.bg_feedback_success)
                iconView.text = IconFont.SUCCESS
                iconView.setTextColor(container.context.getColor(R.color.success))
            }
            Status.WARNING -> {
                iconBg.setBackgroundResource(R.drawable.bg_feedback_warning)
                iconView.text = IconFont.WARNING
                iconView.setTextColor(container.context.getColor(R.color.warning))
            }
            Status.ERROR -> {
                iconBg.setBackgroundResource(R.drawable.bg_feedback_error)
                iconView.text = IconFont.ERROR
                iconView.setTextColor(container.context.getColor(R.color.error))
            }
            Status.LOCATION -> {
                iconBg.setBackgroundResource(R.drawable.bg_feedback_success)
                iconView.text = IconFont.LOCATION
                iconView.setTextColor(container.context.getColor(R.color.success))
            }
        }

        // 设置标题
        view.findViewById<TextView>(R.id.tipTitle).text = title

        // 设置描述（可选）
        val descView = view.findViewById<TextView>(R.id.tipDesc)
        if (desc != null) {
            descView.text = desc
            descView.visibility = View.VISIBLE
        }

        // 倒计时
        val backBtn = view.findViewById<TextView>(R.id.tipBackBtn)
        if (back) {
            if (showCountdown) {
                backBtn.visibility = View.VISIBLE
                backBtn.typeface = typeface
            }

            // 启动倒计时
            timer = object : CountDownTimer(countdown * 1000L, 1000L) {
                override fun onTick(millisUntilFinished: Long) {
                    if (showCountdown) {
                        val seconds = (millisUntilFinished / 1000) + 1
                        backBtn.text = "${IconFont.BACK} ${seconds}s"
                    }
                }

                override fun onFinish() {
                    dismiss()
                    if (step > 0) {
                        onBack?.invoke()
                    }
                }
            }.start()

            // 点击立即关闭（不等倒计时）
            if (showCountdown) {
                backBtn.setOnClickListener {
                    dismiss()
                    if (step > 0) {
                        onBack?.invoke()
                    }
                }
            }
        }

        // 显示弹窗
        container.addView(view)
        container.visibility = View.VISIBLE

        // 淡入 + 缩放动画
        val content = view.findViewById<View>(R.id.tipContent)
        content.alpha = 0f
        content.scaleX = 0.8f
        content.scaleY = 0.8f

        val fadeIn = ObjectAnimator.ofFloat(content, "alpha", 0f, 1f)
        val scaleX = ObjectAnimator.ofFloat(content, "scaleX", 0.8f, 1f)
        val scaleY = ObjectAnimator.ofFloat(content, "scaleY", 0.8f, 1f)

        AnimatorSet().apply {
            playTogether(fadeIn, scaleX, scaleY)
            duration = 250
            interpolator = OvershootInterpolator(1.2f)
            start()
        }
    }

    /** 关闭弹窗 */
    fun dismiss() {
        timer?.cancel()
        timer = null
        tipView?.let { container.removeView(it) }
        tipView = null
        container.visibility = View.GONE
    }

    /** 弹窗是否正在显示 */
    val isShowing: Boolean get() = tipView != null
}
