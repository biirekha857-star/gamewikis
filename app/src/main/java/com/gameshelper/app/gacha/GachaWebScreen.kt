package com.gameshelper.app.gacha

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.gameshelper.app.ui.components.AlertDialog
import com.gameshelper.app.ui.components.ScreenTopBar
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.TextSecondary

/**
 * 内置 WebView：云游戏页通过 shouldInterceptRequest 捕获抽卡历史请求里的 authkey 链接并自动复制。
 * 云游戏为横屏全屏，操作条只保留退出按钮。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GachaWebScreen(
    url: String,
    title: String,
    cloud: Boolean,
    onBack: () -> Unit,
    onCaptured: (String) -> Unit,
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(url) }
    var confirmExit by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("退出云游戏获取") },
            text = { Text("退出后若要再次进入游戏需要重新排队，确定要退出吗？") },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; onBack() }) { Text("确定", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("取消", color = TextSecondary) } }
        )
    }

    androidx.activity.compose.BackHandler(enabled = true) {
        if (cloud) {
            confirmExit = true
        } else {
            val wv = webView
            if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = (if (cloud) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(top = 48.dp)),
            onRelease = { view ->
                webView = null
                runCatching { view.destroy() }
            },
            factory = { ctx ->
                GachaCloudWebView(ctx, cloud) { confirmExit = true }.apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0 Mobile Safari/537.36"
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            url?.let { currentUrl = it }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            url?.let { u ->
                                currentUrl = u
                                GachaLog.extract(u)?.let(onCaptured)
                            }
                        }

                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            request?.url?.toString()?.let { u ->
                                GachaLog.extract(u)?.let(onCaptured)
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val u = request?.url?.toString().orEmpty()
                            if (u.startsWith("weixin://") || u.startsWith("alipays://") || u.startsWith("intent://")) {
                                return runCatching {
                                    val intent = Intent.parseUri(u, Intent.URI_INTENT_SCHEME)
                                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    view?.context?.startActivity(intent)
                                    true
                                }.getOrDefault(true)
                            }
                            return false
                        }

                        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            url?.let { currentUrl = it }
                        }
                    }
                    loadUrl(url)
                    webView = this
                }
            },
            update = { wv -> if (wv.url != url) wv.loadUrl(url) }
        )
        if (!cloud) {
            Box(Modifier.fillMaxWidth().padding(top = 0.dp)) {
                ScreenTopBar(title = title, onBack = {
                    val wv = webView
                    if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
                })
            }
        }
    }
}

private class GachaCloudWebView(
    context: android.content.Context,
    private val isCloud: Boolean,
    private val onBackRequested: () -> Unit,
) : WebView(context) {
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isCloud && event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onBackRequested()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
