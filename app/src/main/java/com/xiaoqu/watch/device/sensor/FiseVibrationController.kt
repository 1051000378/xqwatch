package com.xiaoqu.watch.device.sensor

import android.content.Context
import android.media.MediaPlayer
import android.os.Vibrator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FISE 振动控制实现
 * ���持简单振动和方案振动（嵌套循环 + 音频反馈）
 *
 * 振动算法（与旧版 shockStore.js 一致）：
 * 外层循环 shockCycleTimes 次 {
 *   内层循环 shockTimes 次 {
 *     振动 shockTime 秒
 *     休息 shockIntervalTime 秒
 *   }
 * }
 */
@Singleton
class FiseVibrationController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configManager: VibrationConfigManager,
    private val edgeTtsManager: com.xiaoqu.watch.service.manager.EdgeTtsManager
) : VibrationController {

    /** 系统振动器 */
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

    /** 当前振动协程 Job */
    private var patternJob: Job? = null

    /** 协程作用域 */
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** 当�� MediaPlayer（播放完毕后释��） */
    private var mediaPlayer: MediaPlayer? = null

    /** 执行一次���单振动 */
    @Suppress("DEPRECATION")
    override fun vibrate(durationMs: Long) {
        Timber.d("振动: ${durationMs}ms")
        vibrator.vibrate(durationMs)
    }

    /**
     * 按方案执行振动（不检查开关，直接执行，内部/测试用途）
     * @param pattern 振动方案
     */
    override fun executePattern(pattern: VibrationPattern) {
        stop()

        Timber.d("振动方案: ${pattern.planName}(planId=${pattern.planId})")

        // 播放音频（如果启用且有音频资源）
        if (pattern.voiceState && pattern.audioResId != 0) {
            playAudio(pattern.audioResId, configManager.voiceVolume)
        }

        // 执行振动（如果启用）
        if (pattern.shockState) {
            patternJob = scope.launch {
                executePatternLoop(pattern)
            }
        }
    }

    /**
     * 按 planId 执行振动（推荐对外调用方式）
     * 内部完成：获取方案（优先服务端参数）→ 双层开关检查 → 音量控制
     *
     * 双层开关：
     * - 系统级：方案自身的 shockState/voiceState（MQTT type=7 下发）
     * - 用户级：全局的 userShockEnabled/userVoiceEnabled（MQTT type=8 下发）
     * - 两层都开启才执行
     */
    override fun executeByPlanId(planId: Int) {
        val pattern = configManager.getPattern(planId) ?: run {
            Timber.w("振动: 未找到方案 planId=%d", planId)
            return
        }
        stop()

        val shockOk = pattern.shockState && configManager.userShockEnabled
        val voiceOk = pattern.voiceState && configManager.userVoiceEnabled && pattern.audioResId != 0

        Timber.d("振动方案: %s(planId=%d) shock=%b voice=%b volume=%.2f",
            pattern.planName, pattern.planId, shockOk, voiceOk, configManager.voiceVolume)

        // 振动：系统级开关（方案自身）+ 用户级开关（全局）
        if (shockOk) {
            patternJob = scope.launch {
                executePatternLoop(pattern)
            }
        }

        // 音频：系统级开关 + 用户级开关 + 有音频文件 + TTS 未在播放
        if (voiceOk && !edgeTtsManager.isPlaying) {
            playAudio(pattern.audioResId, configManager.voiceVolume)
        } else if (voiceOk && edgeTtsManager.isPlaying) {
            Timber.d("振动: TTS 播放中，跳过提示音")
        }
    }

    /** 停止当前振动和音频 */
    override fun stop() {
        // 停止振动��程
        patternJob?.cancel()
        patternJob = null
        // 停止硬件振动
        vibrator.cancel()
        // 停止音频
        releaseMediaPlayer()
    }

    /**
     * 执行振动方案的嵌套循环
     * 外层：shockCycleTimes 次
     * 内层：shockTimes 次振动 + 休息
     */
    @Suppress("DEPRECATION")
    private suspend fun executePatternLoop(pattern: VibrationPattern) {
        val vibrateDurationMs = (pattern.shockTime * 1000).toLong()
        val intervalMs = (pattern.shockIntervalTime * 1000).toLong()

        // 外层循环：频次循环
        for (cycle in 0 until pattern.shockCycleTimes) {
            // 内层循环：每频次振动次数
            for (times in 0 until pattern.shockTimes) {
                // 振动
                vibrator.vibrate(vibrateDurationMs)
                // 等待振动��成 + 休息间隔
                delay(vibrateDurationMs + intervalMs)
            }
        }
    }

    /**
     * 播放音频反馈
     * @param resId 音频资源 ID（R.raw.xxx）
     * @param volume 音量 0~1.0（来自服务端 voiceValue/100）
     */
    private fun playAudio(resId: Int, volume: Float) {
        try {
            // 释放上一个 MediaPlayer
            releaseMediaPlayer()
            // 创建并播放
            mediaPlayer = MediaPlayer.create(context, resId)?.apply {
                setVolume(volume, volume) // 左右声道同音量
                setOnCompletionListener {
                    // 播放完毕自动释放
                    it.release()
                    mediaPlayer = null
                }
                start()
            }
        } catch (e: Exception) {
            Timber.w(e, "振动: 音频播放失败")
        }
    }

    /** 释放 MediaPlayer 防止内存泄漏 */
    private fun releaseMediaPlayer() {
        try {
            mediaPlayer?.release()
        } catch (e: Exception) {
            // ignore
        }
        mediaPlayer = null
    }
}
