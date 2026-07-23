package com.xiaoqu.watch.util

import java.security.MessageDigest

/**
 * MD5 哈希工具
 * 对应旧版 md5.js 的 hex_md5()，用于 API 请求签名
 */
object Md5Util {

    /** 计算字符串的 MD5 哈希值（小写 hex） */
    fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5")
        val bytes = digest.digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** 计算字符串的 MD5 哈希值（大写 hex） */
    fun md5Upper(input: String): String {
        return md5(input).uppercase()
    }
}
