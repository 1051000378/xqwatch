package com.xiaoqu.watch.data.task

import com.google.gson.annotations.SerializedName

/**
 * checkNfcType API 响应数据
 * GET nfcInfo/nfcOpenLock 返回，判断 NFC 卡是硬件开锁还是任务打卡
 */
data class NfcTypeResult(
    /** true=硬件开锁设备，false=任务打卡信标 */
    @SerializedName("hardwareNfcFlag") val hardwareNfcFlag: Boolean = false,
    /** 开锁状态（仅 hardwareNfcFlag=true 时有意义）：0=开锁成功 1=设备离线 2=开锁失败 3=无权限 */
    @SerializedName("status") val status: Int = 0,
    /** 附加信息 */
    @SerializedName("content") val content: String? = null
)
