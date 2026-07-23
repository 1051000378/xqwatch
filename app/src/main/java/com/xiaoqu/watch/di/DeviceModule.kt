package com.xiaoqu.watch.di

import com.xiaoqu.watch.device.nfc.FiseNfcController
import com.xiaoqu.watch.device.nfc.NfcController
import com.xiaoqu.watch.device.screen.FiseScreenController
import com.xiaoqu.watch.device.screen.ScreenController
import com.xiaoqu.watch.device.sensor.AccelerometerWakeController
import com.xiaoqu.watch.device.sensor.FiseAccelerometerWake
import com.xiaoqu.watch.device.sensor.FiseVibrationController
import com.xiaoqu.watch.device.sensor.VibrationController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 硬件抽象层 Hilt 绑定模块
 * 将接口绑定到 FISE ROM 实现类
 * 换设备时只需修改此文件的绑定
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DeviceModule {

    /** 屏幕控制：FISE ROM 广播实现 */
    @Binds
    @Singleton
    abstract fun bindScreenController(impl: FiseScreenController): ScreenController

    /** NFC 控制：FISE ROM sysfs 实现 */
    @Binds
    @Singleton
    abstract fun bindNfcController(impl: FiseNfcController): NfcController

    /** 振动控制：标准 Vibrator + MediaPlayer 实现 */
    @Binds
    @Singleton
    abstract fun bindVibrationController(impl: FiseVibrationController): VibrationController

    /** 加速度计抬手亮屏：方案D(WRIST_TILT)优先，降级方案C(Z轴趋势) */
    @Binds
    @Singleton
    abstract fun bindAccelerometerWake(impl: FiseAccelerometerWake): AccelerometerWakeController
}
