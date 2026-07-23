package com.xiaoqu.watch.data.task

import com.google.gson.annotations.SerializedName

/**
 * 语音附件数据类
 * 用户上报任务可能包含语音描述
 */
data class VoiceItem(
    /** 语音文件 URL */
    @SerializedName("url") val url: String = "",
    /** 语音时长（秒） */
    @SerializedName("voiceLength") val voiceLength: String = ""
)
