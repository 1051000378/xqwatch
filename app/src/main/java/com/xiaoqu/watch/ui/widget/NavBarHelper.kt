package com.xiaoqu.watch.ui.widget

import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import com.xiaoqu.watch.R
import com.xiaoqu.watch.util.DateUtil

/**
 * NavBar 辅助工具
 * 帮助 Fragment 配置导航栏的显示模式（首页模式 / 子页面模式）
 *
 * 使用方式：
 * - 首页：NavBarHelper.setupHomePage(binding.root)
 * - 子页面：NavBarHelper.setupSubPage(binding.root, "标题") { navBack() }
 */
object NavBarHelper {

    /**
     * 设置为首页模式：左=状态图标，中=时间，右=电量
     * @param rootView 包含 layout_nav_bar 的根视图
     */
    fun setupHomePage(rootView: View) {
        // 加载 iconfont 字体
        val typeface = Typeface.createFromAsset(rootView.context.assets, "font/iconfont.ttf")

        // 左侧：显示状态图标，隐藏返回按钮
        rootView.findViewById<View>(R.id.statusIcons)?.visibility = View.VISIBLE
        rootView.findViewById<View>(R.id.btnBack)?.visibility = View.GONE

        // 状态图标设置字体
        applyIconFont(rootView, R.id.iconBluetooth, typeface)
        applyIconFont(rootView, R.id.icon4G, typeface)
        applyIconFont(rootView, R.id.iconNfc, typeface)

        // 中间：显示时间
        rootView.findViewById<TextView>(R.id.navTitle)?.text = DateUtil.formatTimeShort()

        // 右侧：电量图标设置字体
        applyIconFont(rootView, R.id.iconBattery, typeface)
    }

    /**
     * 设置为子页面模式：左=返回按钮，中=标题，右=电量
     * @param rootView 包含 layout_nav_bar 的根视图
     * @param title 页面标题
     * @param onBackClick 返回按钮点击回调
     */
    fun setupSubPage(rootView: View, title: String, onBackClick: () -> Unit) {
        val typeface = Typeface.createFromAsset(rootView.context.assets, "font/iconfont.ttf")

        // 左侧：隐藏状态图标，显示返回按钮
        rootView.findViewById<View>(R.id.statusIcons)?.visibility = View.GONE
        val btnBack = rootView.findViewById<TextView>(R.id.btnBack)
        btnBack?.visibility = View.VISIBLE
        btnBack?.typeface = typeface
        btnBack?.setOnClickListener { onBackClick() }

        // 中间：显示标题
        rootView.findViewById<TextView>(R.id.navTitle)?.text = title

        // 右侧：电量图标设置字体
        applyIconFont(rootView, R.id.iconBattery, typeface)
    }

    /**
     * 更新电量图标
     * @param rootView 包含 layout_nav_bar 的根视图
     * @param level 电量百分比 0-100
     * @param isCharging 是否充电中
     */
    fun updateBattery(rootView: View, level: Int, isCharging: Boolean) {
        val iconBattery = rootView.findViewById<TextView>(R.id.iconBattery) ?: return
        iconBattery.text = IconFont.getBatteryIcon(level, isCharging)
        // 充电中显示绿色，低电量显示红色，其他白色
        val colorRes = when {
            isCharging -> R.color.charge_green
            level <= 10 -> R.color.disconnect_red
            else -> R.color.text_primary
        }
        iconBattery.setTextColor(iconBattery.context.getColor(colorRes))
    }

    /**
     * 更新蓝牙状态图标
     */
    fun updateBluetooth(rootView: View, isConnected: Boolean) {
        val icon = rootView.findViewById<TextView>(R.id.iconBluetooth) ?: return
        icon.text = if (isConnected) IconFont.BLUETOOTH else IconFont.BLUETOOTH_OFF
        icon.setTextColor(icon.context.getColor(
            if (isConnected) R.color.text_primary else R.color.text_secondary
        ))
    }

    /**
     * 更新 4G 状态图标
     */
    fun update4G(rootView: View, isConnected: Boolean) {
        val icon = rootView.findViewById<TextView>(R.id.icon4G) ?: return
        icon.text = if (isConnected) IconFont.SIGNAL_4G else IconFont.SIGNAL_4G_OFF
        icon.setTextColor(icon.context.getColor(
            if (isConnected) R.color.text_primary else R.color.text_secondary
        ))
    }

    /**
     * 更新时间显示（首页模式下每秒调用）
     * @param rootView 包含 layout_nav_bar 的根视图
     */
    fun updateTime(rootView: View) {
        rootView.findViewById<TextView>(R.id.navTitle)?.text = DateUtil.formatTimeShort()
    }

    /** 为 TextView 设置 iconfont 字体 */
    private fun applyIconFont(rootView: View, viewId: Int, typeface: Typeface) {
        rootView.findViewById<TextView>(viewId)?.typeface = typeface
    }
}
