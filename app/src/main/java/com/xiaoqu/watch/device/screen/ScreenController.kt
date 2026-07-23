package com.xiaoqu.watch.device.screen

/**
 * 屏幕控制接口（硬件抽象层）
 * 封装亮屏/熄屏操作，换设备时只需替换实现类
 */
interface ScreenController {
    /** 获取屏幕是否亮着 */
    fun isScreenOn(): Boolean
    /** 亮屏 */
    fun turnOn()
    /** 熄屏 */
    fun turnOff()
}
