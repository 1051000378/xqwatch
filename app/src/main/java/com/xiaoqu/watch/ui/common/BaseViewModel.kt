package com.xiaoqu.watch.ui.common

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xiaoqu.watch.network.ApiResult
import kotlinx.coroutines.launch

/**
 * 所有 ViewModel 的基类
 * 提供通用的 Loading/Error 状态管理和安全调用方法
 */
open class BaseViewModel : ViewModel() {

    private val _loading = MutableLiveData(false)
    val loading: LiveData<Boolean> = _loading

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    /**
     * 安全调用：自动管理 loading 和 error 状态
     */
    protected fun <T> launch(
        block: suspend () -> ApiResult<T>,
        onSuccess: (T) -> Unit,
        onError: ((String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            when (val result = block()) {
                is ApiResult.Success -> onSuccess(result.data)
                is ApiResult.Error -> {
                    _error.value = result.message
                    onError?.invoke(result.message)
                }
                is ApiResult.NetworkError -> {
                    val msg = "网络连接异常"
                    _error.value = msg
                    onError?.invoke(msg)
                }
            }
            _loading.value = false
        }
    }

    /**
     * 子类覆盖，实现重新加载（配合 StateLayout 重试按钮）
     */
    open fun retry() {}
}
