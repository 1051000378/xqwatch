package com.xiaoqu.watch.ui.info

import android.view.LayoutInflater
import android.view.ViewGroup
import com.xiaoqu.watch.databinding.FragmentInfoBinding
import com.xiaoqu.watch.ui.common.BaseFragment
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class InfoFragment : BaseFragment<FragmentInfoBinding>() {

    override fun createBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentInfoBinding {
        return FragmentInfoBinding.inflate(inflater, container, false)
    }
}
