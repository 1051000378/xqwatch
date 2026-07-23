package com.xiaoqu.watch.app

import android.content.Context
import timber.log.Timber
import kotlin.system.exitProcess

/**
 * 全局崩溃处理器
 * 捕获未处理的异常，记录崩溃日志后杀进程
 * Launcher 模式下系统会自动重启应用，无需主动设置重启
 *
 * 注册时机：WatchApplication.onCreate
 */
class CrashHandler(private val context: Context) : Thread.UncaughtExceptionHandler {

    /** 系统默认的异常处理器（备用） */
    private val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    /** 注册为全局异常处理器 */
    fun init() {
        Thread.setDefaultUncaughtExceptionHandler(this)
        Timber.d("CrashHandler 已注册")
    }

    /**
     * 处理未捕获的异常
     * 1. 记录崩溃日志（Timber）
     * 2. 杀进程，让系统自动重启 Launcher
     */
    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        Timber.e(throwable, "应用崩溃 [线程: ${thread.name}]")

        // 杀进程，系统检测到 Launcher 退出后会自动重启
        android.os.Process.killProcess(android.os.Process.myPid())
        exitProcess(1)
    }
}
