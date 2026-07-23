package com.xiaoqu.watch.data.task

import com.google.gson.annotations.SerializedName

/**
 * 巡检场景数据类
 * 对应 taskInspectScenes 数组中的元素
 */
data class InspectScene(
    /** 场景名称 */
    @SerializedName("name") val name: String = "",
    /** 是否已打卡（1=已打卡，0=未打卡） */
    @SerializedName("isCheck") val isCheck: Int = 0,
    /** 场景状态 */
    @SerializedName("status") val status: Int = 0,
    /** 打卡时间（服务端返回，如 "14:35"） */
    @SerializedName("checkTime") val checkTime: String? = null
) {
    /** 是否已完成打卡 */
    val checked: Boolean get() = isCheck == 1
}
