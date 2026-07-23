package com.xiaoqu.watch.ui.widget

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.xiaoqu.watch.R

/**
 * 确认弹窗（对应旧版 qu-confirm.vue）
 * 半透明遮罩 + 内容区 + 底部取消(×)/确认(✓)图标按钮
 *
 * 使用方式：
 * ```
 * val confirm = QuConfirmDialog(binding.dialogContainer)
 * confirm.show(
 *     contentView = myContentView,  // 或传 contentText
 *     onConfirm = { /* 确认操作 */ },
 *     onCancel = { /* 取消操作 */ }
 * )
 * ```
 */
class QuConfirmDialog(
    private val container: FrameLayout
) {
    private var confirmView: View? = null

    /**
     * 显示确认弹窗（自定义内容 View）
     * @param contentView 内容区域的自定义 View
     * @param onConfirm 确认按钮回调
     * @param onCancel 取消按钮回调（默认关闭弹窗）
     */
    fun show(
        contentView: View? = null,
        onConfirm: () -> Unit,
        onCancel: (() -> Unit)? = null
    ) {
        dismiss()

        val view = LayoutInflater.from(container.context)
            .inflate(R.layout.dialog_confirm, container, false)
        confirmView = view

        // 加载 iconfont 字体
        val typeface = Typeface.createFromAsset(container.context.assets, "font/iconfont.ttf")

        // 设置内容区域
        if (contentView != null) {
            val contentContainer = view.findViewById<FrameLayout>(R.id.confirmContent)
            contentContainer.addView(contentView)
        }

        // 取消按钮
        val btnCancel = view.findViewById<TextView>(R.id.btnCancel)
        btnCancel.typeface = typeface
        btnCancel.setOnClickListener {
            dismiss()
            onCancel?.invoke()
        }

        // 确认按钮
        val btnConfirm = view.findViewById<TextView>(R.id.btnConfirm)
        btnConfirm.typeface = typeface
        btnConfirm.setOnClickListener {
            dismiss()
            onConfirm()
        }

        // 点击遮罩不关闭（手表误触概率高）
        view.findViewById<View>(R.id.confirmOverlay).setOnClickListener { /* 拦截点击 */ }

        // 显示弹窗
        container.addView(view)
        container.visibility = View.VISIBLE
    }

    /**
     * 显示确认弹窗（纯文字内容）
     * @param text 提示文字
     * @param onConfirm 确认按钮回调
     * @param onCancel 取消按钮回调
     */
    fun showText(
        text: String,
        onConfirm: () -> Unit,
        onCancel: (() -> Unit)? = null
    ) {
        val textView = TextView(container.context).apply {
            this.text = text
            setTextColor(context.getColor(R.color.text_primary))
            textSize = 15f
            gravity = android.view.Gravity.CENTER
        }
        show(contentView = textView, onConfirm = onConfirm, onCancel = onCancel)
    }

    /** 关闭弹窗 */
    fun dismiss() {
        confirmView?.let { container.removeView(it) }
        confirmView = null
        container.visibility = View.GONE
    }

    /** 弹窗是否正在显示 */
    val isShowing: Boolean get() = confirmView != null
}
