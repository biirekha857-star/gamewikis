package com.gameshelper.app.update

import android.content.Context

/**
 * 记录公告阅读状态：存内容哈希（hashCode），首次弹一次，内容变了会再次弹出。
 */
class AnnouncementStateStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("announcement_state", Context.MODE_PRIVATE)

    fun isUnseen(contentHash: String): Boolean =
        prefs.getString("last_seen_hash", null) != contentHash

    fun markSeen(contentHash: String) {
        prefs.edit().putString("last_seen_hash", contentHash).apply()
    }
}
