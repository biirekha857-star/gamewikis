package com.gameshelper.app.overlay

import kotlinx.coroutines.flow.MutableStateFlow

/** 悬浮窗运行状态（主界面与设置页观察它来显示开关状态）。 */
object OverlayState {
    val running = MutableStateFlow(false)
}
