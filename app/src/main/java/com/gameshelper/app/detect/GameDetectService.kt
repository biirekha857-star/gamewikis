package com.gameshelper.app.detect

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.gameshelper.app.data.GameStateStore
import com.gameshelper.app.data.SettingsStore
import com.gameshelper.app.wiki.WikiPackManager

/**
 * 自动识别当前游戏（可选，默认关闭）。
 * 只监听窗口切换事件、读取前台应用包名，匹配数据包 meta.package_names 后切换共享的"当前游戏"。
 * 不读取窗口内容（canRetrieveWindowContent=false），不保存任何界面信息。
 */
class GameDetectService : AccessibilityService() {

    private var packManager: WikiPackManager? = null
    private var settingsStore: SettingsStore? = null
    private var gameState: GameStateStore? = null
    private var lastPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        packManager = WikiPackManager(this)
        settingsStore = SettingsStore(this)
        gameState = GameStateStore(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (pkg == lastPackage) return
        lastPackage = pkg
        if (settingsStore?.load()?.autoDetect != true) return
        val target = packManager?.findByPackage(pkg) ?: return
        if (gameState?.currentGameId() != target) {
            gameState?.setCurrentGameId(target)
        }
    }

    override fun onInterrupt() = Unit

    companion object {
        /** 无障碍服务是否已在系统设置中启用（用于设置页展示与开启校验）。 */
        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, GameDetectService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':')
                .mapNotNull { ComponentName.unflattenFromString(it.trim()) }
                .any { it == expected }
        }
    }
}
