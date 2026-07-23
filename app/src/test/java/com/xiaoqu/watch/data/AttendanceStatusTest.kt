package com.xiaoqu.watch.data

import com.google.gson.Gson
import com.xiaoqu.watch.data.punch.AttendanceStatus
import org.junit.Assert.*
import org.junit.Test

/**
 * AttendanceStatus API 契约测试
 * 用实际 API 返回的 JSON 验证 Gson 解析是否正确
 */
class AttendanceStatusTest {

    private val gson = Gson()

    @Test
    fun `parse actual API response - on duty`() {
        // 实际 API 返回（2026-04-29 设备验证）
        val json = """{"code":0,"data":{"onPunchState":1,"actualOnTime":"09:07","offPunchState":0,"actualOffTime":"","workAtStatus":0,"workStatus":0}}"""
        val response = gson.fromJson(json, ApiResponseWrapper::class.java)
        val data = gson.fromJson(gson.toJson(response.data), AttendanceStatus::class.java)

        assertEquals(1, data.onPunchState)
        assertEquals("09:07", data.actualOnTime)
        assertEquals(0, data.offPunchState)
        assertEquals("", data.actualOffTime)
        assertEquals(0, data.workStatus)
        assertEquals(0, data.workAtStatus)
    }

    @Test
    fun `parse default values when fields missing`() {
        val json = """{}"""
        val data = gson.fromJson(json, AttendanceStatus::class.java)
        assertEquals(0, data.onPunchState)
        assertEquals(0, data.offPunchState)
        assertNull(data.actualOnTime)
        assertNull(data.actualOffTime)
    }

    /** 辅助类：模拟 ApiResponse 外层结构 */
    data class ApiResponseWrapper(val code: Int = 0, val data: Any? = null)
}
