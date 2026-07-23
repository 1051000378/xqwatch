package com.xiaoqu.watch.network

import com.xiaoqu.watch.data.prefs.DevicePrefs
import com.xiaoqu.watch.data.prefs.UserPrefs
import com.xiaoqu.watch.util.Md5Util
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MD5 签名拦截器
 * 自动为每个请求添加 signature、imei、timeStamp 请求头
 *
 * 签名算法（与旧版一致）：
 * signature = MD5(MD5(imei).upper() + MD5(timeStamp + phone).upper()).upper()
 */
@Singleton
class SignatureInterceptor @Inject constructor(
    private val devicePrefs: DevicePrefs,
    private val userPrefs: UserPrefs
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val imei = devicePrefs.imei
        val phone = userPrefs.mobile
        val timeStamp = System.currentTimeMillis().toString()

        val signature = Md5Util.md5Upper(
            Md5Util.md5Upper(imei) + Md5Util.md5Upper(timeStamp + phone)
        )

        val request = chain.request().newBuilder()
            .addHeader("signature", signature)
            .addHeader("imei", imei)
            .addHeader("timeStamp", timeStamp)
            .build()

        return chain.proceed(request)
    }
}
