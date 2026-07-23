package com.xiaoqu.watch.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.xiaoqu.watch.R
import timber.log.Timber

/**
 * OTA 更新弹窗 View（全屏覆盖）
 *
 * 三种状态：
 * - DISCOVER: "发现新版本" + "立即更新" 按钮
 * - DOWNLOADING: "请勿关机！正在升级系统..." + 进度条
 * - ERROR: "下载失败" + "重新下载" 按钮
 *
 * 添加到 activity_main.xml 最顶层，默认 GONE。
 * 通过 show(state) 显示，不提供关闭方式（强制更新）。
 */
class UpdateDialogView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val tvIcon: TextView
    private val tvTitle: TextView
    private val tvDesc: TextView
    private val progressContainer: View
    private val progressBar: View
    private val tvProgress: TextView
    private val btnAction: TextView

    /** 按钮点击回调（"立即更新"或"重新下载"） */
    var onActionClick: (() -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_update_dialog, this, true)
        tvIcon = findViewById(R.id.tvIcon)
        tvTitle = findViewById(R.id.tvTitle)
        tvDesc = findViewById(R.id.tvDesc)
        progressContainer = findViewById(R.id.progressContainer)
        progressBar = findViewById(R.id.progressBar)
        tvProgress = findViewById(R.id.tvProgress)
        btnAction = findViewById(R.id.btnAction)

        btnAction.setOnClickListener { onActionClick?.invoke() }
    }

    /** 显示"发现新版本"状态 */
    fun showDiscover() {
        visibility = View.VISIBLE
        tvIcon.text = "\ue60e"
        tvTitle.text = "发现新版本"
        tvDesc.visibility = View.GONE
        progressContainer.visibility = View.GONE
        tvProgress.visibility = View.GONE
        btnAction.visibility = View.VISIBLE
        btnAction.text = "立即更新"
        Timber.d("OTA弹窗: 显示发现新版本")
    }

    /** 显示"下载中"状态 */
    fun showDownloading() {
        visibility = View.VISIBLE
        tvIcon.text = "\ueb2c"
        tvTitle.text = "请勿关机！"
        tvDesc.visibility = View.VISIBLE
        tvDesc.text = "正在升级系统..."
        progressContainer.visibility = View.VISIBLE
        tvProgress.visibility = View.VISIBLE
        tvProgress.text = "0%"
        btnAction.visibility = View.GONE
        // 进度条初始归零
        setProgressPercent(0)
        Timber.d("OTA弹窗: 显示下载中")
    }

    /**
     * 更新下载进度
     * @param percent 百分比 0~100，-1 表示总大小未知
     * @param downloadedBytes 已下载字节数
     */
    fun updateProgress(percent: Int, downloadedBytes: Long = 0) {
        if (percent >= 0) {
            setProgressPercent(percent)
            tvProgress.text = "${percent}%"
        } else {
            // 未知进度：显示已下载大小
            val mb = downloadedBytes / 1024f / 1024f
            tvProgress.text = String.format("已下载 %.1f MB", mb)
        }
    }

    /** 显示"下载失败"状态 */
    fun showError(message: String = "下载失败") {
        tvIcon.text = "\ue60e"
        tvTitle.text = message
        tvDesc.visibility = View.GONE
        progressContainer.visibility = View.GONE
        tvProgress.visibility = View.GONE
        btnAction.visibility = View.VISIBLE
        btnAction.text = "重新下载"
        Timber.d("OTA弹窗: 显示错误 %s", message)
    }

    /** 隐藏弹窗 */
    fun hide() {
        visibility = View.GONE
    }

    /**
     * 设置进度条百分比（用 post 确保在布局完成后设置宽度）
     */
    private fun setProgressPercent(percent: Int) {
        progressContainer.post {
            val containerWidth = progressContainer.width
            if (containerWidth > 0) {
                val barWidth = containerWidth * percent / 100
                val params = progressBar.layoutParams
                params.width = barWidth
                progressBar.layoutParams = params
            }
        }
    }
}
