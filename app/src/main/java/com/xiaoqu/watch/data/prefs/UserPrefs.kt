package com.xiaoqu.watch.data.prefs

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 用户绑定信息存储（解绑时清除）
 * 对应旧版 uni.setStorage('bondUser', {...})
 */
@Singleton
class UserPrefs @Inject constructor(
    @ApplicationContext context: Context
) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    var userId: Long
        get() = sp.getLong(KEY_USER_ID, 0)
        set(value) = sp.edit().putLong(KEY_USER_ID, value).apply()

    var mobile: String
        get() = sp.getString(KEY_MOBILE, "") ?: ""
        set(value) = sp.edit().putString(KEY_MOBILE, value).apply()

    var userName: String
        get() = sp.getString(KEY_USER_NAME, "") ?: ""
        set(value) = sp.edit().putString(KEY_USER_NAME, value).apply()

    var headUrl: String
        get() = sp.getString(KEY_HEAD_URL, "") ?: ""
        set(value) = sp.edit().putString(KEY_HEAD_URL, value).apply()

    /** 是否已绑定用户 */
    val isBound: Boolean
        get() = userId > 0

    /** 保存用户绑定信息 */
    fun saveUser(userId: Long, mobile: String, userName: String, headUrl: String) {
        sp.edit()
            .putLong(KEY_USER_ID, userId)
            .putString(KEY_MOBILE, mobile)
            .putString(KEY_USER_NAME, userName)
            .putString(KEY_HEAD_URL, headUrl)
            .apply()
    }

    /** 解绑时清除所有用户数据 */
    fun clear() {
        sp.edit().clear().apply()
    }

    companion object {
        private const val KEY_USER_ID = "user_id"
        private const val KEY_MOBILE = "mobile"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_HEAD_URL = "head_url"
    }
}
