package com.gameshelper.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gameshelper.app.overlay.OverlayNav
import com.gameshelper.app.ui.AppRoot
import com.gameshelper.app.ui.theme.GamesHelperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleOverlayIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            GamesHelperTheme {
                AppRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOverlayIntent(intent)
    }

    /** 处理悬浮窗发起的内置页面跳转（例如在应用内播放攻略视频） */
    private fun handleOverlayIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == OverlayNav.ACTION_PLAY_VIDEO) {
            val bvid = intent.getStringExtra(OverlayNav.EXTRA_BVID).orEmpty()
            val title = intent.getStringExtra(OverlayNav.EXTRA_TITLE).orEmpty()
            if (bvid.isNotBlank()) OverlayNav.deliverVideo(bvid, title)
            // 消费掉，避免 Activity 重建时重复跳转
            intent.action = null
            intent.removeExtra(OverlayNav.EXTRA_BVID)
            intent.removeExtra(OverlayNav.EXTRA_TITLE)
        }
    }
}
