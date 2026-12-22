package com.gameshelper.app.overlay

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gameshelper.app.MainActivity

/**
 * 悬浮窗 → 主应用的页内跳转通道。
 * 悬浮窗里的功能与应用内保持一致：直接进入应用内原生页面，而不是跳浏览器。
 */
object OverlayNav {
    const val ACTION_PLAY_VIDEO = "com.gameshelper.app.action.PLAY_VIDEO"
    const val EXTRA_BVID = "bvid"
    const val EXTRA_TITLE = "title"

    data class VideoRequest(val bvid: String, val title: String, val seq: Long)

    /** AppRoot 观察此值并跳转到应用内视频播放页 */
    var pendingVideo by mutableStateOf<VideoRequest?>(null)
        private set

    /** 悬浮窗发起跳转时递增，悬浮窗据此把面板收成悬浮球，避免遮住目标页面 */
    var collapseSeq by mutableStateOf(0)
        private set

    private var seq = 0L

    fun playVideo(context: Context, bvid: String, title: String) {
        collapseSeq++
        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_PLAY_VIDEO
                putExtra(EXTRA_BVID, bvid)
                putExtra(EXTRA_TITLE, title)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            context.startActivity(intent)
        }
    }

    /** MainActivity 收到 Intent 后转存，由 AppRoot 消费 */
    fun deliverVideo(bvid: String, title: String) {
        pendingVideo = VideoRequest(bvid, title, ++seq)
    }

    fun consumeVideo(req: VideoRequest) {
        if (pendingVideo?.seq == req.seq) pendingVideo = null
    }
}
