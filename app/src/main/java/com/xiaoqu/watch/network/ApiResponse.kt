package com.xiaoqu.watch.network

import com.google.gson.annotations.SerializedName

/**
 * 服务端统一响应格式
 * { "code": 0, "data": {...}, "err": "错误信息" }
 */
data class ApiResponse<T>(
    @SerializedName("code") val code: Int = 0,
    @SerializedName("data") val data: T? = null,
    @SerializedName("err") val err: String? = null
) {
    val isSuccess: Boolean get() = code == 0
    val isUnbound: Boolean get() = code == CODE_UNBOUND

    companion object {
        /** 解绑状态码 */
        const val CODE_UNBOUND = 104
    }
}
