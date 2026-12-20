package com.gameshelper.app.pack

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.gameshelper.app.update.AppLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** 站点 packs.json 里的一项资源包。 */
@Serializable
data class RemotePack(
    val gameId: String,
    val gameName: String = "",
    val packVersion: String = "",
    val url: String = "",
    /** 备用下载源（如 GitHub 镜像）；主源失败时按顺序重试 */
    val mirrors: List<String> = emptyList(),
    val size: Long = 0L,
    val sha256: String = "",
    val packages: List<String> = emptyList(),
    val updatedAt: String = "",
) {
    val sizeMb: String
        get() = if (size > 0) String.format("%.1f MB", size / 1024.0 / 1024.0) else ""
}

@Serializable
data class PackCatalog(
    val version: Int = 1,
    val packs: List<RemotePack> = emptyList(),
)

/**
 * 资源包清单：静态文件，和公告/更新清单同一个站点。
 * 拉取失败返回 null（调用方决定是否提示）。
 */
object PackCatalogFetcher {

    private const val TIMEOUT_SEC = 15L

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetch(): PackCatalog? = withContext(Dispatchers.IO) {
        fetchFrom(AppLinks.PACK_CATALOG)
            ?: fetchFrom(AppLinks.PACK_CATALOG_FALLBACK)
            ?: fetchFrom(AppLinks.PACK_CATALOG_FALLBACK_GITEE)
    }

    private fun fetchFrom(url: String): PackCatalog? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string()?.takeIf { it.isNotBlank() } ?: return null
            json.decodeFromString<PackCatalog>(body)
        }
    }.getOrNull()
}

/** 根据清单里的包名检测本机已安装的游戏。 */
object InstalledGameDetector {

    fun installedGameIds(context: Context, catalog: PackCatalog): Set<String> {
        val pm = context.packageManager
        val visible = HashSet<String>()
        // Android 11+ 包可见性：manifest <queries> 里声明了 LAUNCHER intent，
        // 通过桌面启动项枚举已安装应用，这样以后清单里新增游戏包名也无需改 APK。
        runCatching {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0).forEach { ri ->
                ri.activityInfo?.packageName?.let { visible += it }
            }
        }
        val result = LinkedHashSet<String>()
        for (pack in catalog.packs) {
            if (pack.packages.any { it in visible || isInstalled(pm, it) }) result += pack.gameId
        }
        return result
    }

    private fun isInstalled(pm: PackageManager, pkg: String): Boolean =
        runCatching {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
}
