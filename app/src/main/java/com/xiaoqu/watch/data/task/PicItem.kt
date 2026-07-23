package com.xiaoqu.watch.data.task

import com.google.gson.annotations.SerializedName

/**
 * 图片附件数据类
 * 用户上报任务可能包含图片描述
 */
data class PicItem(
    /** 图片 URL */
    @SerializedName("url") val url: String = ""
)
