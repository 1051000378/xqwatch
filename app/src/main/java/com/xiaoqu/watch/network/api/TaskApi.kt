package com.xiaoqu.watch.network.api

import com.xiaoqu.watch.data.task.NfcTypeResult
import com.xiaoqu.watch.data.task.TaskDetail
import com.xiaoqu.watch.data.task.TaskItem
import com.xiaoqu.watch.data.task.TaskStatistics
import com.xiaoqu.watch.network.ApiResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * 任务相关 API 接口
 */
interface TaskApi {

    /** 首页任务统计（接单池/待打卡/待完成） */
    @GET("watchTask/statisticsNew")
    suspend fun getStatistics(): ApiResponse<TaskStatistics>

    /** 获取任务列表（按状态筛选） */
    @POST("watchTask/queryTaskIds")
    suspend fun getTaskIds(@Body params: HashMap<String, Any>): ApiResponse<List<TaskItem>>

    /** 任务详情 */
    @POST("watchTask/lookTaskDetail")
    suspend fun getTaskDetail(@Body params: HashMap<String, Any>): ApiResponse<TaskDetail>

    /** 抢单 */
    @POST("task/grabTask")
    suspend fun grabTask(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** 无场景打卡（直接确认） */
    @POST("task/assignToBeginTask")
    suspend fun assignToBeginTask(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** 确认完成 */
    @POST("task/completeTask")
    suspend fun completeTask(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** NFC 单个任务打卡（有场景打卡） */
    @POST("watchTask/nfcToBeginTask")
    suspend fun nfcToBeginTask(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** NFC 批量任务打卡（返回键主动打卡） */
    @POST("watchTask/nfcBatchBeginTask")
    suspend fun nfcBatchBeginTask(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** 检查 NFC 类型（批量打卡 or 硬件开锁） */
    @GET("nfcInfo/nfcOpenLock")
    suspend fun checkNfcType(@Query("nfcId") nfcId: String): ApiResponse<NfcTypeResult>
}
