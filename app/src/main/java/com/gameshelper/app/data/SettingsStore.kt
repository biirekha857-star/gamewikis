package com.gameshelper.app.data

import android.content.Context

/**
 * 设置持久化：过渡动画默认开启（anim_v2 新键，避免旧版本写入的 anim=false 覆盖新默认值）；
 * panelOpacity 为悬浮窗面板不透明度（0.5..1.0，默认 1.0 不透明）。
 */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        blurEnabled = prefs.getBoolean("blur", false),
        // 改用 anim_v2：旧包曾把默认值 false 写入 "anim"，升级后动画仍被关掉
        animationsEnabled = prefs.getBoolean("anim_v2", true),
        panelOpacity = prefs.getFloat("panel_opacity", 1f).coerceIn(0.5f, 1f)
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putBoolean("blur", settings.blurEnabled)
            .putBoolean("anim_v2", settings.animationsEnabled)
            .putFloat("panel_opacity", settings.panelOpacity.coerceIn(0.5f, 1f))
            .apply()
    }
}
