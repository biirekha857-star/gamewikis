package com.gameshelper.app.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.TextSecondary
import org.json.JSONObject

/**
 * 战绩接口风控人机验证：在 WebView 里加载米游社下发的极验（GeeTest）参数，
 * 由用户自己拖动滑块完成验证；通过后把 geetest 结果回传给调用方去换取 x-rpc-challenge。
 * 不破解、不代答。
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun RecordCaptchaScreen(
    gt: String,
    challenge: String,
    newCaptcha: Boolean,
    onCancel: () -> Unit,
    onVerified: (String) -> Unit
) {
    var error by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val main = remember { Handler(Looper.getMainLooper()) }

    BackHandler { onCancel() }

    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar("人机验证", onBack = onCancel)
        Text(
            "米游社检测到当前请求需要验证。拖动下方滑块完成验证，通过后自动继续读取全部角色。",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.pagePadding().padding(top = 4.dp, bottom = 4.dp)
        )
        error?.let {
            Text(
                it,
                color = Danger,
                fontSize = 12.sp,
                modifier = Modifier.pagePadding().padding(top = 4.dp)
            )
        }
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp),
            onRelease = { v ->
                webView = null
                runCatching { v.destroy() }
            },
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView?,
                            request: android.webkit.WebResourceRequest?,
                            errorResponse: android.webkit.WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                val desc = errorResponse?.description?.toString().orEmpty()
                                if (desc.isNotBlank()) error = "验证页加载失败：$desc"
                            }
                        }
                    }
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onVerify(json: String) {
                            main.post { onVerified(json) }
                        }

                        @JavascriptInterface
                        fun onError(message: String) {
                            main.post { error = message.ifBlank { "验证失败，请重试" } }
                        }
                    }, "GameCaptcha")
                    loadDataWithBaseURL(
                        "https://static.geetest.com/",
                        captchaHtml(gt, challenge, newCaptcha),
                        "text/html",
                        "utf-8",
                        null
                    )
                }.also { webView = it }
            }
        )
    }
}

private fun captchaHtml(gt: String, challenge: String, newCaptcha: Boolean): String {
    val gtJs = JSONObject.quote(gt)
    val chJs = JSONObject.quote(challenge)
    val newJs = if (newCaptcha) "true" else "false"
    return """
<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
<style>
  html,body{margin:0;padding:0;background:#f7f8f5;font-family:sans-serif}
  #wrap{padding:20px 0}
  #captcha{width:92%;max-width:360px;margin:0 auto}
  #hint{text-align:center;color:#7d898c;font-size:12px;margin-top:14px}
</style>
</head>
<body>
<div id="wrap"><div id="captcha"></div><div id="hint">请拖动滑块完成验证</div></div>
<script src="https://static.geetest.com/static/js/gt.0.5.0.js"></script>
<script>
function start(){
  if(!window.initGeetest){
    document.getElementById('hint').innerText='验证组件加载失败，请退出重试';
    window.GameCaptcha.onError('验证组件加载失败，请检查网络后重试');
    return;
  }
  initGeetest({
    gt:$gtJs,
    challenge:$chJs,
    offline:false,
    https:true,
    lang:'zh-cn',
    new_captcha:$newJs,
    product:'float',
    width:'100%'
  }, function(captcha){
    captcha.appendTo('#captcha');
    captcha.onSuccess(function(){
      var v = captcha.getValidate() || {};
      var out = {
        geetest_challenge: v.geetest_challenge || '',
        geetest_validate: v.geetest_validate || '',
        geetest_seccode: v.geetest_seccode || ''
      };
      if(!out.geetest_challenge || !out.geetest_validate || !out.geetest_seccode){
        window.GameCaptcha.onError('验证结果不完整，请重新拖动');
        return;
      }
      window.GameCaptcha.onVerify(JSON.stringify(out));
    });
    if(captcha.onError) captcha.onError(function(err){ window.GameCaptcha.onError('验证失败，请重试' + (err && err.code !== undefined ? '（错误码 ' + err.code + '）' : '')); });
    if(captcha.onClose) captcha.onClose(function(){ window.GameCaptcha.onError('验证已关闭，请重新拖动'); });
  });
}
if(document.readyState === 'complete') start(); else window.addEventListener('load', start);
</script>
</body>
</html>
""".trimIndent()
}
