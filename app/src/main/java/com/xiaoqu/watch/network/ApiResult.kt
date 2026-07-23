package com.xiaoqu.watch.network

/**
 * 统一的 API 返回结果封装
 * 调用方用 when 表达式处理，编译器强制覆盖所有情况
 */
sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val code: Int, val message: String) : ApiResult<Nothing>()
    data class NetworkError(val exception: Throwable) : ApiResult<Nothing>()
}
