package com.gameshelper.app.update

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 公告拉取：本地磁盘缓存 → 远程静态 md → APK 内置 assets/announcement 保底。
 * forceRefresh = true 时跳过磁盘缓存直接拉远程（手动查看公告用）。
 */
class AnnouncementService(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient(),
) {
    companion object {
        private const val TAG = "AnnouncementService"
        private const val CACHE_DIR = "announcement_v2"
        private const val ASSET_DIR = "announcement"
        private const val TIMEOUT_SEC = 10L
    }

    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.filesDir, CACHE_DIR).apply { mkdirs() }

    suspend fun load(english: Boolean = false, forceRefresh: Boolean = false): String =
        withContext(Dispatchers.IO) {
            val lang = if (english) "en" else "zh"
            val cacheFile = File(cacheDir, "announcement_$lang.md")

            if (!forceRefresh && cacheFile.exists()) {
                runCatching { cacheFile.readText() }
                    .getOrNull()?.takeIf { it.isNotBlank() }
                    ?.let {
                        Log.d(TAG, "命中本地缓存 $lang")
                        return@withContext it
                    }
            }

            fetchRemote(english)?.let { text ->
                runCatching { cacheFile.writeText(text) }
                    .onFailure { Log.w(TAG, "写缓存失败", it) }
                Log.d(TAG, "远程公告拉取成功 $lang (${text.length} 字)")
                return@withContext text
            }

            if (cacheFile.exists()) {
                runCatching { cacheFile.readText() }
                    .getOrNull()?.takeIf { it.isNotBlank() }
                    ?.let {
                        Log.w(TAG, "远程失败，用旧缓存 $lang")
                        return@withContext it
                    }
            }

            Log.w(TAG, "远程失败，用内置资源 $lang")
            readAsset(english)
        }

    private fun fetchRemote(english: Boolean): String? = runCatching {
        val url = if (english) AppLinks.ANNOUNCEMENT_EN else AppLinks.ANNOUNCEMENT_ZH
        val client = httpClient.newBuilder()
            .connectTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.w(TAG, "HTTP ${resp.code} $url")
                return null
            }
            resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }.onFailure { Log.w(TAG, "拉取远程公告失败", it) }.getOrNull()

    private fun readAsset(english: Boolean): String = runCatching {
        val name = if (english) "announcement_en.md" else "announcement_zh.md"
        appContext.assets.open("$ASSET_DIR/$name").bufferedReader().use { it.readText() }
    }.getOrElse { e ->
        Log.e(TAG, "读内置公告失败", e)
        "（公告加载失败：${e.message}）"
    }
}
