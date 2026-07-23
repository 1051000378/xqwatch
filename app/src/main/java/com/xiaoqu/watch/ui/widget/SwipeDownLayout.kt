package com.xiaoqu.watch.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * 支持下拉手势检测的 FrameLayout
 * 在 onInterceptTouchEvent 中检测向下滑动，触发回调
 * 不消费事件，子 View 的水平滑动（如 ViewPager2）不受影响
 *
 * 原理同 SwipeRefreshLayout：在事件分发给子 View 之前先观察，
 * 只有明确的垂直下拉才拦截
 */
class SwipeDownLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    companion object {
        /** 最小下拉距离（像素） */
        private const val SWIPE_THRESHOLD_PX = 80
        /** 触摸容差：垂直距离必须大于水平距离的倍数 */
        private const val DIRECTION_RATIO = 1.5f
    }

    /** 下拉触发回调 */
    var onSwipeDown: (() -> Unit)? = null

    /** 是否启用下拉检测（面板打开时禁用） */
    var swipeEnabled = true

    private var startX = 0f
    private var startY = 0f
    private var swiped = false

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!swipeEnabled) return false

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                swiped = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (swiped) return false

                val dy = ev.y - startY
                val dx = ev.x - startX

                // 向下滑动超过阈值，且垂直方向为主
                if (dy > SWIPE_THRESHOLD_PX && abs(dy) > abs(dx) * DIRECTION_RATIO) {
                    swiped = true
                    onSwipeDown?.invoke()
                    // 不拦截事件（return false），让子 View 继续处理
                    // 这样 ViewPager2 的左右滑动不会被打断
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                swiped = false
            }
        }
        // 始终返回 false：不拦截事件，只观察
        return false
    }
}
