package com.gameshelper.app.data

import android.content.Context

/**
 * 设置持久化：毛玻璃与动画默认关闭（省电档），用户可单独开启；
 * panelOpacity 为悬浮窗面板不透明度（0.5..1.0，默认 1.0 不透明）。
 */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        blurEnabled = prefs.getBoolean("blur", false),
        animationsEnabled = prefs.getBoolean("anim", false),
        autoDetect = prefs.getBoolean("auto_detect", false),
        panelOpacity = prefs.getFloat("panel_opacity", 1f).coerceIn(0.5f, 1f)
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putBoolean("blur", settings.blurEnabled)
            .putBoolean("anim", settings.animationsEnabled)
            .putBoolean("auto_detect", settings.autoDetect)
            .putFloat("panel_opacity", settings.panelOpacity.coerceIn(0.5f, 1f))
            .apply()
    }
}
