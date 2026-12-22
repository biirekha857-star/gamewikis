package com.gameshelper.app.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val BILI_UA =
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private data class BiliStream(
    val url: String,
    val quality: String,
    val title: String
)

/** B 站网页端基础 Cookie：先从指纹接口取 buvid3，避免 api 直接返回 HTTP 412 风控。 */
@Volatile
private var biliCookie: String? = null

private fun biliBaseCookie(): String {
    biliCookie?.let { return it }
    val cookie = runCatching {
        val c = URL("https://api.bilibili.com/x/frontend/finger/spi").openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", BILI_UA)
        c.setRequestProperty("Referer", "https://www.bilibili.com/")
        val t = c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        c.disconnect()
        val d = JSONObject(t).optJSONObject("data")
        val b3 = d?.optString("b_3").orEmpty()
        val b4 = d?.optString("b_4").orEmpty()
        if (b3.isNotBlank()) "buvid3=$b3; buvid4=$b4" else ""
    }.getOrDefault("")
    biliCookie = cookie
    return cookie
}

private fun biliGet(url: String): String {
    fun once(): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", BILI_UA)
        c.setRequestProperty("Referer", "https://www.bilibili.com/")
        c.setRequestProperty("Origin", "https://www.bilibili.com")
        c.setRequestProperty("Accept", "application/json, text/plain, */*")
        c.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
        val cookie = biliBaseCookie()
        if (cookie.isNotBlank()) c.setRequestProperty("Cookie", cookie)
        try {
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else (c.errorStream ?: c.inputStream)
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally {
            c.disconnect()
        }
    }
    var (code, text) = once()
    if (code !in 200..299) {
        // 412 常见于指纹未生效，清掉缓存再取一次新指纹
        biliCookie = null
        val r = once()
        code = r.first; text = r.second
    }
    if (code !in 200..299) error("网络请求失败（HTTP $code）")
    return text
}

private fun fetchBiliStream(bvid: String): Result<BiliStream> = runCatching {
    // 1. 取 cid：优先用轻量的分 P 列表接口（比 view 接口更少触发风控），失败再退回 view
    var cid = 0L
    var title = ""
    val pageRoot = runCatching { JSONObject(biliGet("https://api.bilibili.com/x/player/pagelist?bvid=$bvid")) }.getOrNull()
    if (pageRoot != null && pageRoot.optInt("code", -1) == 0) {
        val arr = pageRoot.optJSONArray("data")
        val first = if (arr != null && arr.length() > 0) arr.optJSONObject(0) else null
        cid = first?.optLong("cid") ?: 0L
        title = first?.optString("part").orEmpty()
    }
    if (cid <= 0L) {
        val viewRoot = JSONObject(biliGet("https://api.bilibili.com/x/web-interface/view?bvid=$bvid"))
        if (viewRoot.optInt("code", -1) != 0) {
            error(viewRoot.optString("message").ifBlank { "获取视频信息失败（${viewRoot.optInt("code")}）" })
        }
        val viewData = viewRoot.optJSONObject("data") ?: error("视频信息为空")
        cid = viewData.optLong("cid")
        title = viewData.optString("title")
    }
    if (cid <= 0L) error("没有拿到视频 cid")

    // 2. 取可播放流：html5 平台 + mp4 单文件（免登录最高 720P）；失败时依次换参数重试
    val playUrls = listOf(
        "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=64&fnval=1&platform=html5&high_quality=1",
        "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=64&fnval=0",
        "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=32&fnval=1&platform=html5"
    )
    var playFound: JSONObject? = null
    var lastErr: String? = null
    for (u in playUrls) {
        val r = runCatching { JSONObject(biliGet(u)) }.getOrNull()
        if (r != null && r.optInt("code", -1) == 0 && r.optJSONObject("data") != null) { playFound = r; break }
        lastErr = r?.optString("message")?.ifBlank { null } ?: lastErr
    }
    val root = playFound ?: error(lastErr ?: "获取播放地址失败")
    if (root.optInt("code", -1) != 0) {
        error(root.optString("message").ifBlank { "获取播放地址失败（${root.optInt("code")}）" })
    }
    val playRoot = root
    val d = playRoot.optJSONObject("data") ?: error("播放地址为空")
    val durl = d.optJSONArray("durl") ?: error("这个视频没有可播放的 mp4 流")
    val first = durl.optJSONObject(0) ?: error("播放流为空")
    val url = first.optString("url")
    if (url.isBlank()) error("播放地址为空")
    val q = d.optInt("quality", 0)
    val quality = when {
        q >= 80 -> "1080P"
        q >= 64 -> "720P"
        q >= 32 -> "480P"
        else -> "标清"
    }
    BiliStream(url, quality, title)
}

/**
 * 应用内原生播放 B 站视频：通过公开接口取 mp4 播放流（免登录最高 720P），用系统 VideoView 播放。
 * 不再依赖 WebView，避免 B 站站点对 WebView 的黑屏拦截。
 */
@Composable
fun VideoPlayerScreen(bvid: String, title: String, onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    var stream by remember { mutableStateOf<BiliStream?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var prepared by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(bvid) {
        loading = true; error = null
        val r = withContext(Dispatchers.IO) { fetchBiliStream(bvid) }
        loading = false
        r.onSuccess { stream = it }
            .onFailure { error = it.message ?: "加载失败" }
    }

    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar(stream?.title?.takeIf { it.isNotBlank() } ?: title.ifBlank { "攻略视频" }, onBack = onBack, trailing = {
            TextButton(onClick = { runCatching { uriHandler.openUri("https://www.bilibili.com/video/$bvid") } }) {
                Text("在 B 站打开", color = Accent, fontSize = 13.sp)
            }
        })

        Box(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                .aspectRatio(16f / 9f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            when {
                loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    Text("正在获取播放地址…", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                }
                error != null -> Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("视频加载失败", color = Color.White, fontSize = 14.sp)
                    Text(error ?: "", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, textAlign = TextAlign.Center)
                    Button(
                        onClick = { runCatching { uriHandler.openUri("https://www.bilibili.com/video/$bvid") } },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                    ) { Text("在 B 站打开", fontSize = 13.sp) }
                }
                else -> {
                    val s = stream
                    if (s != null) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setOnPreparedListener { mp ->
                                        prepared = true
                                        playError = null
                                        mp.isLooping = false
                                        start()
                                        controller.show(0)
                                    }
                                    setOnErrorListener { _, what, extra ->
                                        playError = "播放器错误（$what / $extra）"
                                        true
                                    }
                                    // 必须带 Referer，否则 B 站 CDN 会拒绝播放流
                                    setVideoURI(
                                        Uri.parse(s.url),
                                        mapOf(
                                            "Referer" to "https://www.bilibili.com/",
                                            "User-Agent" to BILI_UA
                                        )
                                    )
                                }
                            },
                            onRelease = { it.stopPlayback() }
                        )
                        if (!prepared && playError == null) {
                            Text("正在缓冲…", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        playError?.let {
            Text("播放出错：$it", color = Color(0xFFC0392B), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        }
        val s = stream
        if (s != null) {
            Text(
                "清晰度：${s.quality}（免登录可用最高 720P）· 点击画面显示进度条，可拖动、暂停。",
                color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }
        Text(
            "如无法播放，可点右上角「在 B 站打开」。",
            color = TextSecondary, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
        )
    }
}
