package com.xiaoqu.watch.service.manager

/**
 * MQTT 连接配置常量
 */
object MqttConfig {
    /** TCP 端口（标准 MQTT 端口） */
    const val PORT = 1883

    /** 认证用户名（所有手表设备共用） */
    const val USERNAME = "watch"

    /** 认证密码 */
    const val PASSWORD = "xiaoquwatch"

    /** 心跳间隔（秒）— 满足 ≥60s 功耗红线，与旧版 mqtt.js 默认值一致，避免 4G NAT 超时断连 */
    const val KEEP_ALIVE_INTERVAL = 60

    /** 连接超时（秒） */
    const val CONNECTION_TIMEOUT = 15

    /** 是否自动重连（Paho 内置指数退避：1s→2s→4s→...→128s） */
    const val AUTO_RECONNECT = true

    /** 清除会话（每次连接重新订阅） */
    const val CLEAN_SESSION = true

    /** 订阅 QoS — 设备专属 Topic */
    const val QOS_DEVICE = 2

    /** 订阅 QoS — 广播 Topic */
    const val QOS_BROADCAST = 0

    /** 广播 Topic：手表参数变更 */
    const val TOPIC_WATCH_PARAMS = "WatchSetParamsInit"

    /** 广播 Topic：振动方案变更 */
    const val TOPIC_SHOCK_PARAMS = "WatchShockSetParamsInit"
}
