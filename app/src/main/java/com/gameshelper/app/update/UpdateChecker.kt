package com.gameshelper.app.update

import android.util.Log
import com.gameshelper.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 检查更新：先拉 update.md，失败/格式不对再回退 update.json。
 * 自动检查时静默失败；手动检查由调用方根据 failed 给出提示。
 */
class UpdateChecker(private val httpClient: OkHttpClient = OkHttpClient()) {

    companion object {
        private const val TAG = "UpdateChecker"
        private const val TIMEOUT_SEC = 10L
        private const val NO_CACHE = "no-cache"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    data class Result(
        val hasUpdate: Boolean,
        val forced: Boolean,
        val manifest: UpdateManifest?,
        val failed: Boolean = false,
    ) {
        companion object {
            val NONE = Result(false, false, null)
            val FAILED = Result(false, false, null, failed = true)
        }
    }

    suspend fun check(): Result = withContext(Dispatchers.IO) {
        runCatching {
            val manifest = fetchMarkdown() ?: fetchJson()
            if (manifest == null) {
                Log.w(TAG, "两份清单都拿不到，跳过更新检查")
                return@withContext Result.FAILED
            }
            val current = BuildConfig.VERSION_CODE
            val hasUpdate = manifest.versionCode > current
            val mustUpdate = manifest.forceUpdate || current < manifest.minSupportedVersionCode
            Log.d(TAG, "current=$current remote=${manifest.versionCode} hasUpdate=$hasUpdate forced=$mustUpdate")
            Result(hasUpdate, mustUpdate, manifest.takeIf { hasUpdate })
        }.getOrElse { e ->
            Log.w(TAG, "检查更新失败（静默）", e)
            Result.FAILED
        }
    }

    private fun fetchMarkdown(): UpdateManifest? {
        val body = fetch(AppLinks.UPDATE_MANIFEST_MD, "text/markdown, text/plain, */*") ?: return null
        val manifest = UpdateManifestParser.parseMarkdown(body)
        if (manifest == null) {
            Log.w(TAG, "update.md 解析失败，回退 update.json")
            return null
        }
        return manifest.withDownloadFallback()
    }

    private fun fetchJson(): UpdateManifest? {
        val body = fetch(AppLinks.UPDATE_MANIFEST_JSON, "application/json") ?: return null
        val manifest = runCatching { json.decodeFromString<UpdateManifest>(body) }
            .onFailure { Log.w(TAG, "update.json 解析失败", it) }
            .getOrNull() ?: return null
        return manifest.withDownloadFallback()
    }

    private fun UpdateManifest.withDownloadFallback(): UpdateManifest =
        if (apkUrl.isBlank()) copy(apkUrl = AppLinks.DOWNLOAD_FALLBACK_URL) else this

    private fun fetch(url: String, accept: String): String? = runCatching {
        val client = httpClient.newBuilder()
            .connectTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", NO_CACHE)
            .header("Pragma", NO_CACHE)
            .header("Accept", accept)
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.d(TAG, "HTTP ${resp.code} $url")
                return null
            }
            resp.body?.string()?.takeIf { it.isNotBlank() }
        }
    }.onFailure { Log.w(TAG, "请求失败 $url", it) }.getOrNull()
}
