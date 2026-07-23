package com.xiaoqu.watch.data.task

import com.google.gson.annotations.SerializedName

/**
 * 任务列表项数据类
 * queryTaskIds 返回：id + name
 * 其他接口可能返回更多字段
 */
data class TaskItem(
    @SerializedName("id") val id: Long = 0,
    /** 任务名称（queryTaskIds 返回 name 字段） */
    @SerializedName("name") val name: String = "",
    /** 任务名称（其他接口可能返回 taskName 字段） */
    @SerializedName("taskName") val taskName: String = "",
    /** 任务编号 */
    @SerializedName("no") val no: String = "",
    /** 地点名称 */
    @SerializedName("positionName") val positionName: String = "",
    /** 积分 */
    @SerializedName("point") val point: Int = 0,
    /** 状态：2=待抢单, 3=待打卡, 4=进行中, 1=已完成 */
    @SerializedName("status") val status: Int = 0,
    /** 任务类型 */
    @SerializedName("taskType") val taskType: Int = 0,
    /** 开始时间 */
    @SerializedName("beginTime") val beginTime: String = "",
    /** 结束时间 */
    @SerializedName("endTime") val endTime: String = ""
) {
    /** 获取显示名称（优先 name，其次 taskName） */
    val displayName: String get() = name.ifEmpty { taskName }
}
