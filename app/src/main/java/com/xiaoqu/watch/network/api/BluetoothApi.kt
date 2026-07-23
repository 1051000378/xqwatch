package com.xiaoqu.watch.network.api

import com.xiaoqu.watch.network.ApiResponse
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * 蓝牙扫描相关 API
 */
interface BluetoothApi {

    /** 上报蓝牙信标扫描结果，返回匹配的任务列表 */
    @POST("watchTask/bluetoothScanTask")
    suspend fun uploadScanResult(@Body params: HashMap<String, Any>): ApiResponse<List<Any>>
}
