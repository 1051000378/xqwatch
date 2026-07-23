package com.xiaoqu.watch.data.device

import com.google.gson.annotations.SerializedName

/**
 * 设备绑定信息数据类
 * 对应 getWatchByImei API 返回和 MQTT messageType=2 消息中的用户信息
 */
data class WatchBindInfo(
    @SerializedName("userId") val userId: Long = 0,
    @SerializedName("mobile") val mobile: String = "",
    @SerializedName("userName") val userName: String = "",
    @SerializedName("headUrl") val headUrl: String = ""
)
