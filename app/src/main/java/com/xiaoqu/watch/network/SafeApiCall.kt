package com.xiaoqu.watch.network

import timber.log.Timber
import java.io.EOFException

/**
 * 安全 API 调用封装
 * 将 Retrofit suspend 调用转换为 ApiResult
 * 处理：正常响应、业务错误、空响应、网络异常
 */
suspend fun <T> safeApiCall(call: suspend () -> ApiResponse<T>): ApiResult<T> {
    return try {
        val response = call()
        if (response.isSuccess) {
            @Suppress("UNCHECKED_CAST")
            ApiResult.Success(response.data as T)
        } else {
            ApiResult.Error(response.code, response.err ?: "未知错误")
        }
    } catch (e: EOFException) {
        // 服务端返回 200 但 body 为空（无数据），视为成功但数据为 null
        Timber.d("API 返回空响应")
        @Suppress("UNCHECKED_CAST")
        ApiResult.Success(null as T)
    } catch (e: Exception) {
        Timber.w(e, "网络请求异常")
        ApiResult.NetworkError(e)
    }
}
