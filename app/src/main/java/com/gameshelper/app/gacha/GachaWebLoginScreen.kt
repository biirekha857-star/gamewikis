package com.gameshelper.app.gacha

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.TextSecondary

/**
 * 应用内米游社官方登录页（H5）。
 * 不破解/不绕过验证：人机验证、短信确认都由官方页面自己完成；
 * 登录成功后只从 WebView 的 CookieManager 读取登录态 Cookie 回传给调用方。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GachaWebLoginScreen(
    onBack: () -> Unit,
    onCookies: (Map<String, String>) -> Unit
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    val context = LocalContext.current

    fun collectCookies(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        runCatching {
            val cm = CookieManager.getInstance()
            cm.flush()
            for (url in listOf(
                "https://user.mihoyo.com/",
                "https://www.miyoushe.com/",
                "https://mihoyo.com/"
            )) {
                val raw = cm.getCookie(url) ?: continue
                for ((k, v) in GachaCore.parseCookieText(raw)) out[k] = v
            }
        }
        return out
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar("米游社登录", onBack = onBack, trailing = {
            TextButton(onClick = { onCookies(collectCookies()) }) {
                Text("已完成登录", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        })
        Text(
            "在下方官方页面完成登录与人机验证；登录成功后点右上角「已完成登录」。",
            color = TextSecondary,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp)
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            onRelease = { view ->
                webView = null
                runCatching { view.destroy() }
            },
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {}
                        override fun onPageFinished(view: WebView?, url: String?) {}
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val u = request?.url?.toString() ?: return false
                            // 非 http(s)（如唤起米游社 App 的 scheme）交给系统处理
                            if (!u.startsWith("http://") && !u.startsWith("https://")) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(u))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                                return true
                            }
                            return false
                        }
                    }
                    webChromeClient = WebChromeClient()
                    loadUrl("https://user.mihoyo.com/")
                }.also { webView = it }
            }
        )
    }
}
