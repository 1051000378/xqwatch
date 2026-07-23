package com.xiaoqu.watch.ui.common

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.NavController
import androidx.viewbinding.ViewBinding

/**
 * 所有 Fragment 的基类
 * 提供 ViewBinding 管理、圆角 SafeArea padding、导航工具方法
 */
abstract class BaseFragment<VB : ViewBinding> : Fragment() {

    private var _binding: VB? = null
    protected val binding get() = _binding!!

    /**
     * 子类实现：创建 ViewBinding
     */
    abstract fun createBinding(inflater: LayoutInflater, container: ViewGroup?): VB

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = createBinding(inflater, container)

        // 圆角屏 SafeArea padding（顶部由 NavBar 自行处理，底部和左右由各布局自行设置）
        // NavBar 已移入各 Fragment 布局，root 不再统一加 padding

        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null // 防止内存泄漏
    }

    /**
     * 获取主 NavController（支持 ViewPager2 内的 Fragment 向上查找）
     */
    protected fun findMainNavController(): NavController {
        var fragment: Fragment? = this
        while (fragment != null) {
            try {
                return androidx.navigation.fragment.NavHostFragment.findNavController(fragment)
            } catch (e: IllegalStateException) {
                fragment = fragment.parentFragment
            }
        }
        throw IllegalStateException("No NavController found")
    }

    /**
     * 设置标题栏返回按钮（物理返回键被拦截，页面返回靠标题栏按钮）
     */
    protected fun setupBackButton(backButton: View) {
        backButton.setOnClickListener {
            findMainNavController().popBackStack()
        }
    }
}
