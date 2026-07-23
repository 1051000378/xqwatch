package com.xiaoqu.watch.app

import android.app.Application
import com.xiaoqu.watch.BuildConfig
import dagger.hilt.android.HiltAndroidApp
import org.conscrypt.Conscrypt
import timber.log.Timber
import java.security.Security

/**
 * 应用入口（@HiltAndroidApp 触发 Hilt 代码生成）
 *
 * 初始化序列（必须保持 < 500ms）：
 * 1. Conscrypt TLS 提供者（解决 Android 8.1 HTTPS 握手兼容）
 * 2. Timber 日志
 * 3. CrashHandler 崩溃恢复
 * 其他初始化延迟到 MainActivity/HomeFragment
 */
@HiltAndroidApp
class WatchApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // 1. 注册 Conscrypt 为首选 TLS 提供者（必须在任何网络请求之前）
        // 解决 Android 8.1 设备连阿里云 OSS 等服务器 TLS 握手失败的问题
        Security.insertProviderAt(Conscrypt.newProvider(), 1)

        // 2. Timber 日志（release 不输出，防止信息泄漏）
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }

        // 3. 崩溃处理器（记录日志 + 杀进程，系统自动重启 Launcher）
        CrashHandler(this).init()

        Timber.d("WatchApplication initialized (Conscrypt TLS enabled)")
    }
}
