package com.xiaoqu.watch.network.api

import com.xiaoqu.watch.data.device.WatchBindInfo
import com.xiaoqu.watch.network.ApiResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * 通用 API 接口（绑定、版本检查、设备状态）
 * 其他模块的 API 在各自模块开发时添加
 */
interface CommonApi {

    /** 绑定确认 */
    @POST("watch/bindWatchConfirm")
    suspend fun bindWatchConfirm(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** 根据 IMEI 查询手表绑定信息（返回用户数据则已绑定，否则未绑定） */
    @GET("watch/getWatchByImei")
    suspend fun getWatchByImei(@Query("imei") imei: String): ApiResponse<WatchBindInfo>

    /** 检查版本更新（POST，传当前版本号，返回是否有更新+下载地址） */
    @POST("newAppVersion/queryWatch")
    suspend fun checkVersion(@Body params: HashMap<String, Any>): ApiResponse<Map<String, Any>>

    /** 上报设备状态（电量、蓝牙、NFC等） */
    @POST("watch/setWatchStatusByImeiFormWatch")
    suspend fun reportDeviceStatus(@Body params: HashMap<String, Any>): ApiResponse<Any>

    /** 上报日志 */
    @POST("watchTestLog")
    suspend fun reportLog(@Body params: HashMap<String, Any>): ApiResponse<Any>
}
