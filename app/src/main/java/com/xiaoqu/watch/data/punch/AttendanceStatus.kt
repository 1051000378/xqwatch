package com.xiaoqu.watch.data.punch

/**
 * 考勤状态（对应 GET /watchTask/myCurrentAttendance 响应）
 *
 * 按钮显示规则：
 * - onPunchState=0 → 显示"上班打卡"
 * - onPunchState=1, offPunchState=0 → 显示"下班打卡"
 * - onPunchState=1, offPunchState=1 → 显示"撤销打卡" + "下班打卡"
 */
data class AttendanceStatus(
    /** 上班打卡状态: 0=未打卡, 1=已打卡 */
    val onPunchState: Int = 0,
    /** 下班打卡状态: 0=未打卡, 1=已打卡 */
    val offPunchState: Int = 0,
    /** 上班打卡时间（如 "09:07"） */
    val actualOnTime: String? = null,
    /** 下班打卡时间 */
    val actualOffTime: String? = null,
    /** 工作状态（服务端额外字段，暂未使用） */
    val workStatus: Int = 0,
    /** 考勤状态（服务端额外字段，暂未使用） */
    val workAtStatus: Int = 0
)
