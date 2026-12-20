package com.gameshelper.app.data

import android.content.Context
import android.content.SharedPreferences

/**
 * "当前游戏" 的共享存储：主 App、悬浮窗服务、自动识别服务都通过它读写 / 监听。
 * 切换游戏只改这一个值，三处各自响应刷新。
 */
class GameStateStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun currentGameId(): String = prefs.getString(KEY_CURRENT, null) ?: DEFAULT_GAME_ID

    fun setCurrentGameId(id: String) {
        prefs.edit().putString(KEY_CURRENT, id).apply()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS = "game_state"
        const val KEY_CURRENT = "current_game"
        const val DEFAULT_GAME_ID = "hsr"
    }
}
