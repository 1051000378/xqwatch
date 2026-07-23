package com.xiaoqu.watch.network.api

import com.xiaoqu.watch.data.punch.AttendanceStatus
import com.xiaoqu.watch.network.ApiResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * 考勤打卡 API 接口
 */
interface PunchApi {

    /** 查询当前考勤状态 */
    @GET("watchTask/myCurrentAttendance")
    suspend fun getAttendance(): ApiResponse<AttendanceStatus>

    /** NFC 考勤打卡（上班/下班） */
    @POST("watchTask/nfcOnAndOffPunch")
    suspend fun nfcPunch(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** 撤销打卡 */
    @POST("watchTask/revokePunch")
    suspend fun revokePunch(@Body params: HashMap<String, Any>): ApiResponse<Any>
}
