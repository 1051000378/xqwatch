package com.xiaoqu.watch.network

import com.google.gson.Gson
import com.xiaoqu.watch.data.prefs.UserPrefs
import com.xiaoqu.watch.event.AppEvent
import com.xiaoqu.watch.event.EventBus
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 解绑拦截器
 * 检测 API 返回 code=104 时，自动清除用户数据并发送解绑事件
 * 使用 peekBody 安全读取响应体，不影响后续解析
 */
@Singleton
class UnbindInterceptor @Inject constructor(
    private val userPrefs: UserPrefs,
    private val eventBus: EventBus,
    private val gson: Gson
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())

        // 只处理成功的 HTTP 响应
        if (response.isSuccessful) {
            try {
                // peekBody 安全读取副本，不消耗原始 body
                val peekBody = response.peekBody(1024)
                val json = peekBody.string()

                if (json.isNotEmpty()) {
                    val apiResponse = gson.fromJson(json, ApiResponse::class.java)
                    if (apiResponse?.isUnbound == true) {
                        Timber.w("收到 code=104，执行自动解绑")
                        userPrefs.clear()
                        runBlocking {
                            eventBus.emit(AppEvent.DeviceUnbound)
                        }
                    }
                }
            } catch (e: Exception) {
                // 解析异常不影响正常请求
                Timber.w(e, "解绑检测异常")
            }
        }

        return response
    }
}
