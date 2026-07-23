package com.xiaoqu.watch.data.task

import com.google.gson.annotations.SerializedName

/**
 * 任务详情数据类
 * 对应 watchTask/lookTaskDetail API 实际返回字段
 */
data class TaskDetail(
    @SerializedName("id") val id: Long = 0,
    /** 派单号 */
    @SerializedName("no") val no: String = "",
    /** 任务名称 */
    @SerializedName("name") val name: String = "",
    /** 任务类型：0=计划,1=监控,2=指派,3=用户上报,4=巡检上报,5=巡检任务 */
    @SerializedName("taskType") val taskType: Int = 0,
    /** 状态：2=待抢单,3=待打卡,4=进行中,5/6=完成 */
    @SerializedName("status") val status: Int = 0,
    /** 积分（服务端返回 Double） */
    @SerializedName("point") val point: Double = 0.0,
    /** 派单时间 "04.28 09:10" */
    @SerializedName("sendTime") val sendTime: String = "",
    /** 创建时间 */
    @SerializedName("createTime") val createTime: String = "",
    /** 预计完成时间（指派任务） */
    @SerializedName("preFinishTime") val preFinishTime: String? = null,
    /** 过期时间 */
    @SerializedName("expireTime") val expireTime: String? = null,
    /** 确认时间 */
    @SerializedName("confirmTime") val confirmTime: String? = null,
    /** 操作时间 */
    @SerializedName("actionTime") val actionTime: String? = null,
    /** 完成时间 */
    @SerializedName("finishTime") val finishTime: String? = null,
    /** 打卡地点列表（非空=有场景打卡） */
    @SerializedName("taskPositions") val taskPositions: List<String>? = null,
    /** 巡检场景列表（taskType=5，含打卡状态） */
    @SerializedName("taskInspectScenes") val taskInspectScenes: List<InspectScene>? = null,
    /** 协作人状态：1=有协作人 */
    @SerializedName("userStatus") val userStatus: Int = 0,
    /** 协作人列表 */
    @SerializedName("workTogether") val workTogether: List<Any>? = null,
    /** 巡检人员 */
    @SerializedName("inspectUser") val inspectUser: List<String>? = null,
    /** 巡检开始时间 */
    @SerializedName("executeTimeStart") val executeTimeStart: String? = null,
    /** 巡检结束时间 */
    @SerializedName("executeTimeEnd") val executeTimeEnd: String? = null,
    /** 创建人/上报人 */
    @SerializedName("createName") val createName: String = "",
    /** 任务描述 */
    @SerializedName("content") val content: String = "",
    /** 任务标准 */
    @SerializedName("standard") val standard: String = "",
    /** 任务要求（黄色提示） */
    @SerializedName("taskRequire") val taskRequire: String? = null,
    /** 图片附件（用户上报任务可能包含图片） */
    @SerializedName("uploadPic") val uploadPic: List<PicItem>? = null,
    /** 语音附件（用户上报任务可能包含语音描述） */
    @SerializedName("voice") val voice: List<VoiceItem>? = null,
    /** 打卡标志 */
    @SerializedName("clockFlag") val clockFlag: Int = 0
) {
    /** 是否有打卡地点（决定打卡方式：有=NFC，无=直接确认） */
    val hasPosition: Boolean get() = !taskPositions.isNullOrEmpty()

    /** 是否有语音附件（用户上报任务） */
    val hasVoice: Boolean get() = !voice.isNullOrEmpty()

    /** 是否有图片附件（用户上报任务） */
    val hasPictures: Boolean get() = !uploadPic.isNullOrEmpty()

    /** 地点显示文字（多个用逗号分隔） */
    val positionText: String get() = taskPositions?.joinToString(",") ?: ""

    /** 积分显示（去掉小数点） */
    val pointText: String get() = if (point > 0) "+${point.toInt()}" else "0"

    /** 任务名带类型前缀 */
    val displayName: String get() {
        val prefix = when (taskType) {
            2 -> "指派:"
            3, 4 -> "上报:"
            5 -> "巡检:"
            else -> ""
        }
        return "$prefix$name"
    }
}
