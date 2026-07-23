package com.xiaoqu.watch.data.task

import com.google.gson.annotations.SerializedName

/**
 * 首页任务统计数据
 * 对应 watchTask/statisticsNew API 返回
 */
data class TaskStatistics(
    /** 接单池（待抢单） */
    @SerializedName("waitForTask") val waitForTask: Int = 0,
    /** 待打卡 */
    @SerializedName("treatTask") val treatTask: Int = 0,
    /** 待完成 */
    @SerializedName("incompleteTask") val incompleteTask: Int = 0
)
