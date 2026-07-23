package com.xiaoqu.watch.network

import com.xiaoqu.watch.BuildConfig

/**
 * 环境配置
 * debug 构建 → develop 环境
 * release 构建 → production 环境
 */
object EnvConfig {
    /** HTTP API 基础地址 */
    val serviceUrl: String = BuildConfig.SERVICE_URL
    /** MQTT 服务器地址（不含端口，端口在 MqttConfig 中定义） */
    val mqttHost: String = BuildConfig.MQTT_HOST
}
