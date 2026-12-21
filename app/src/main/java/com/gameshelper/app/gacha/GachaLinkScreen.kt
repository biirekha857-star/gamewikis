package com.gameshelper.app.gacha

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Green
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun qrBitmap(text: String, size: Int = 640): ImageBitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    for (y in 0 until size) for (x in 0 until size) {
        bmp.setPixel(x, y, if (m[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
    return bmp.asImageBitmap()
}

private fun copyText(ctx: Context, text: String) {
    runCatching {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("gacha", text))
    }
}

/** 云游戏地址 */
private val CLOUD_GAMES = listOf(
    "ys" to ("云·原神" to "https://ys.mihoyo.com/cloud/#/"),
    "sr" to ("云·星穹铁道" to "https://sr.mihoyo.com/cloud/#/")
)

/** 微信小程序跳转 scheme（原版 HoYoGet 的配置；拿不到配置时退化为打开微信）。 */
private const val WECHAT_MINI_SCHEME = "weixin://dl/business/?t="
private const val WECHAT_APP_PATH = "weixin://"

@Composable
fun GachaLinkScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    if (ctx == null) { onBack(); return }

    val session = remember { GachaSession(ctx).also { it.load() } }
    val prefs = remember { GachaPrefs(ctx) }
    val api = remember { GachaApi(ctx, prefs) }

    var tab by remember { mutableStateOf(0) } // 0 账号登录 1 ADB 2 云游戏
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var msgOk by remember { mutableStateOf(true) }
    var ver by remember { mutableStateOf(0) }
    fun refresh() { ver++ }

    // ---- 账号登录 ----
    var loginMode by remember { mutableStateOf(-1) } // -1 无 0 网页 1 扫码 2 Cookie 3 短信 4 密码
    var showWebLogin by remember { mutableStateOf(false) }
    var roles by remember { mutableStateOf<List<GachaRole>>(emptyList()) }
    var link by remember { mutableStateOf<String?>(null) }

    // 扫码
    var qrImg by remember { mutableStateOf<ImageBitmap?>(null) }
    var qrTicket by remember { mutableStateOf<String?>(null) }
    var qrStatus by remember { mutableStateOf("") }
    // Cookie
    var cookieText by remember { mutableStateOf("") }
    // 短信
    var smsMobile by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    // 密码
    var pwdAccount by remember { mutableStateOf("") }
    var pwdPassword by remember { mutableStateOf("") }

    fun onLink(url: String, source: LinkSource) {
        if (url.isBlank()) return
        link = url
        GachaLinks.publish(url, source)
        msgOk = true
        msg = "已获取抽卡链接（${source.label}）"
    }

    // 扫码轮询
    LaunchedEffect(qrTicket) {
        val tk = qrTicket ?: return@LaunchedEffect
        while (qrImg != null && qrTicket == tk) {
            delay(2500)
            val st = withContext(Dispatchers.IO) { runCatching { api.queryQrStatus(tk) }.getOrNull() } ?: continue
            when (st.state) {
                GachaApi.QrState.CONFIRMED -> {
                    qrImg = null; qrTicket = null
                    afterStoken(api, session, st.stoken, st.mid, st.nickname) { ok, m -> msgOk = ok; msg = m; refresh() }
                    break
                }
                GachaApi.QrState.EXPIRED -> { qrImg = null; qrTicket = null; qrStatus = "二维码已过期，请刷新后重试"; break }
                GachaApi.QrState.SCANNED -> qrStatus = "已扫码，请在米游社 App 中确认"
                GachaApi.QrState.ERROR -> { qrImg = null; qrTicket = null; qrStatus = st.message.ifBlank { "出错，请重试" }; break }
                else -> { if (st.message.isNotBlank()) qrStatus = st.message }
            }
        }
    }
    DisposableEffect(Unit) { onDispose { qrTicket = null; qrImg = null } }

    // 选到角色后刷新
    LaunchedEffect(ver) {
        val cur = session.current ?: return@LaunchedEffect
        if (cur.stoken.isNotBlank()) {
            val list = withContext(Dispatchers.IO) { runCatching { api.roles(cur.stoken, cur.mid) }.getOrNull() }
            if (list != null) roles = list
        }
    }

    if (link != null) {
        // 获取到链接：直接进入分析页（一条龙）
        GachaAnalyzeScreen(
            url = link!!,
            onBack = { link = null },
            onWeChat = { openWeChat(ctx) },
            onReanalyze = { }
        )
        return
    }

    if (showWebLogin) {
        // 应用内官方 H5 登录：人机验证由官方页面完成，这里只读取登录后的 Cookie
        GachaWebLoginScreen(
            onBack = { showWebLogin = false },
            onCookies = { cookies ->
                showWebLogin = false
                val mid = GachaCore.pickMid(cookies)
                val stoken = GachaCore.pickStoken(cookies)
                val ticket = cookies["login_ticket"].orEmpty()
                val uid = cookies["login_uid"] ?: cookies["stuid"] ?: mid
                when {
                    stoken.isNotBlank() && mid.isNotBlank() -> {
                        busy = true; msg = null
                        afterStoken(api, session, stoken, mid, "") { ok, m -> busy = false; msgOk = ok; msg = m; refresh() }
                    }
                    ticket.isNotBlank() && uid.isNotBlank() -> {
                        busy = true; msg = null
                        scope.launch {
                            val t = withContext(Dispatchers.IO) {
                                runCatching { api.exchangeLoginTicket(ticket, uid) }.getOrNull()
                            }
                            if (t.isNullOrBlank()) {
                                busy = false; msgOk = false; msg = "未读取到登录状态，请在官方页面确认登录成功后再试"
                            } else {
                                afterStoken(api, session, t, mid.ifBlank { uid }, "") { ok, m -> busy = false; msgOk = ok; msg = m; refresh() }
                            }
                        }
                    }
                    else -> { msgOk = false; msg = "未读取到登录状态，请在官方页面完成登录后再点「已完成登录」" }
                }
            }
        )
        return
    }

    Column(Modifier.fillMaxWidth()) {
        ScreenTopBar("抽卡链接", onBack = onBack, trailing = {
            if (session.loggedIn) {
                TextButton(onClick = { session.remove(session.current?.mid.orEmpty()); refresh(); roles = emptyList(); msgOk = true; msg = "已退出登录" }) {
                    Text("退出登录", color = TextSecondary, fontSize = 13.sp)
                }
            }
        })
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            // 方式 tabs
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf("账号登录", "ADB 抓取", "云游戏")
                for ((i, t) in tabs.withIndex()) {
                    val sel = tab == i
                    Text(
                        t, color = if (sel) Color.White else TextPrimary, fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .weight(1f).clip(RoundedCornerShape(9.dp)).background(if (sel) Accent else AppSurfaceHi)
                            .clickable { tab = i; loginMode = -1; msg = null }
                            .padding(vertical = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            when (tab) {
                0 -> AccountTab(
                    session, loginMode, { loginMode = it }, roles,
                    qrImg, qrStatus, qrTicket,
                    cookieText, { cookieText = it },
                    smsMobile, { smsMobile = it }, smsCode, { smsCode = it },
                    pwdAccount, { pwdAccount = it }, pwdPassword, { pwdPassword = it },
                    busy, { busy = it }, { ok, m -> msgOk = ok; msg = m },
                    scope, api,
                    onCreateQr = {
                        busy = true; msg = null; qrStatus = ""
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO) { api.createQrLogin() } }
                            busy = false
                            r.onSuccess { qrImg = qrBitmap(it.url); qrTicket = it.ticket; qrStatus = "等待扫码…" }
                                .onFailure { msgOk = false; msg = "生成二维码失败：${it.message}" }
                        }
                    },
                    onCancelQr = { qrTicket = null; qrImg = null; qrStatus = "" },
                    onOpenWebLogin = { showWebLogin = true },
                    onCookieSave = {
                        val cookies = GachaCore.parseCookieText(cookieText)
                        if (cookies.isEmpty()) { msgOk = false; msg = "没有解析到 Cookie（应为 k=v; k=v 或 JSON）"; return@AccountTab }
                        val mid = GachaCore.pickMid(cookies)
                        val stoken = GachaCore.pickStoken(cookies)
                        if (mid.isBlank() || stoken.isBlank()) { msgOk = false; msg = "Cookie 缺少 mid 或 stoken"; return@AccountTab }
                        afterStoken(api, session, stoken, mid, "") { ok, m -> msgOk = ok; msg = m; refresh(); cookieText = "" }
                    },
                    onSendSms = {
                        busy = true; msg = null
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO) { api.sendSmsCaptcha(smsMobile) } }
                            busy = false
                            val err = r.getOrNull()
                            if (err == null) { msgOk = true; msg = "验证码已发送" } else { msgOk = false; msg = err }
                        }
                    },
                    onLoginSms = {
                        busy = true; msg = null
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO) { api.loginBySms(smsMobile, smsCode) } }
                            busy = false
                            r.onSuccess {
                                afterStoken(api, session, it.stoken, it.mid, it.nickname) { ok, m -> msgOk = ok; msg = m; refresh(); loginMode = -1 }
                            }.onFailure { msgOk = false; msg = it.message ?: "登录失败" }
                        }
                    },
                    onLoginPwd = {
                        busy = true; msg = null
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO) { api.loginByPassword(pwdAccount, pwdPassword) } }
                            busy = false
                            r.onSuccess {
                                afterStoken(api, session, it.stoken, it.mid, it.nickname) { ok, m -> msgOk = ok; msg = m; refresh(); loginMode = -1 }
                            }.onFailure { msgOk = false; msg = it.message ?: "登录失败" }
                        }
                    },
                    onFetchLink = { role ->
                        val cur = session.current ?: return@AccountTab
                        busy = true; msg = null
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO) { api.fetchLinkByAccount(cur.mid, cur.stoken, role) } }
                            busy = false
                            r.onSuccess { u ->
                                if (u == null) { msgOk = false; msg = "该账号不是原神或绝区零，无法通过账号登录取链接" }
                                else onLink(u, LinkSource.ACCOUNT)
                            }.onFailure { msgOk = false; msg = it.message ?: "获取失败" }
                        }
                    }
                )
                1 -> AdbTab(ctx, prefs, busy, { busy = it }, { ok, m -> msgOk = ok; msg = m }, { u -> onLink(u, LinkSource.ADB) }, { refresh() })
                2 -> CloudTab(ctx, { u -> onLink(u, LinkSource.CLOUD) }, { t -> msgOk = false; msg = t })
            }

            // 手动粘贴链接
            Spacer(Modifier.height(14.dp))
            Text("手动粘贴链接", color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            ManualLinkRow(ctx) { u -> onLink(u, LinkSource.ACCOUNT) }

            if (msg != null) {
                Spacer(Modifier.height(10.dp))
                Text(msg!!, color = if (msgOk) Green else Danger, fontSize = 12.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { openWeChat(ctx) }) { Text("在微信小程序中打开", color = TextSecondary, fontSize = 12.sp) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 拿到 stoken 后：换 ltoken 取资料、保存账号、刷新角色。 */
private fun afterStoken(
    api: GachaApi, session: GachaSession, stoken: String, mid: String, nicknameHint: String,
    done: (Boolean, String) -> Unit
) {
    // 需要协程；由调用方用 LaunchedEffect(ver) 触发角色加载，这里只做保存 + 资料
    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
        var nick = nicknameHint
        var uid = ""
        runCatching {
            val lt = api.exchangeToken(stoken, mid, 2)
            val p = api.profileByLtoken(lt, mid)
            if (p != null) { uid = p.uid; if (p.nickname.isNotBlank()) nick = p.nickname }
        }
        val acc = GachaAccount(
            mid = mid, nickname = nick.ifBlank { "[未设置昵称]" }, stoken = stoken, mysUid = uid,
            loginTime = System.currentTimeMillis()
        )
        session.upsert(acc)
        kotlinx.coroutines.withContext(Dispatchers.Main) { done(true, "登录成功") }
    }
}

@Composable
private fun AccountTab(
    session: GachaSession,
    loginMode: Int, setLoginMode: (Int) -> Unit,
    roles: List<GachaRole>,
    qrImg: ImageBitmap?, qrStatus: String, qrTicket: String?,
    cookieText: String, setCookieText: (String) -> Unit,
    smsMobile: String, setSmsMobile: (String) -> Unit,
    smsCode: String, setSmsCode: (String) -> Unit,
    pwdAccount: String, setPwdAccount: (String) -> Unit,
    pwdPassword: String, setPwdPassword: (String) -> Unit,
    busy: Boolean, setBusy: (Boolean) -> Unit,
    setMsg: (Boolean, String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope, api: GachaApi,
    onCreateQr: () -> Unit, onCancelQr: () -> Unit,
    onOpenWebLogin: () -> Unit,
    onCookieSave: () -> Unit, onSendSms: () -> Unit, onLoginSms: () -> Unit,
    onLoginPwd: () -> Unit, onFetchLink: (GachaRole) -> Unit
) {
    val logged = session.loggedIn
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppSurfaceHi).padding(12.dp)) {
        if (logged) {
            Text(
                "已登录米游社" + (session.current?.nickname?.takeIf { !it.startsWith("[") }?.let { "：$it" } ?: ""),
                color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            if (session.current?.mysUid?.isNotBlank() == true) {
                Text("米游社 UID ${session.current!!.mysUid}", color = TextSecondary, fontSize = 11.sp)
            }
        } else {
            Text("未登录米游社", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text("登录后可查询绑定的原神 / 绝区零角色并生成抽卡链接（星铁请用 ADB 或云游戏获取）。", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
    Spacer(Modifier.height(10.dp))

    if (!logged) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val modes = listOf("网页登录", "扫码", "Cookie", "短信", "密码")
            for (i in modes.indices) {
                val sel = loginMode == i
                Text(
                    modes[i], color = if (sel) Color.White else TextPrimary, fontSize = 11.sp,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .background(if (sel) Accent else AppSurfaceHi)
                        .clickable { setLoginMode(i) }.padding(vertical = 7.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        when (loginMode) {
            0 -> {
                Text(
                    "在应用内打开米游社官方登录页：人机验证与短信确认都在官方页面完成，登录后自动读取登录状态。",
                    color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onOpenWebLogin, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                ) {
                    Text("打开官方登录页", fontSize = 13.sp)
                }
            }
            1 -> {
                Text("用米游社 App 扫描二维码并确认登录。", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                if (qrImg != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Image(qrImg, contentDescription = "米游社登录二维码", contentScale = ContentScale.Fit,
                            modifier = Modifier.size(200.dp).clip(RoundedCornerShape(10.dp)))
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(qrStatus.ifBlank { "等待扫码…" }, color = Accent, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = onCancelQr) { Text("取消", color = TextSecondary) }
                    }
                } else {
                    Button(onClick = onCreateQr, enabled = !busy, shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)) {
                        Text(if (busy) "生成中…" else "生成登录二维码", fontSize = 13.sp)
                    }
                }
            }
            2 -> {
                Text("浏览器登录米游社后，复制任意请求的 Cookie 请求头粘贴（至少包含 mid 与 stoken）。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = cookieText, onValueChange = setCookieText,
                    placeholder = { Text("例如：ltuid_v2=123...; ltoken_v2=...; mid=...; stoken=...", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 150.dp)
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onCookieSave, enabled = !busy, shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)) {
                    Text(if (busy) "验证中…" else "保存并登录", fontSize = 13.sp)
                }
            }
            3 -> {
                Text("短信验证码登录（遇人机验证请改用扫码或网页登录）。", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = smsMobile, onValueChange = setSmsMobile, singleLine = true,
                        placeholder = { Text("手机号", fontSize = 12.sp) }, modifier = Modifier.weight(1f))
                    Button(onClick = onSendSms, enabled = !busy && smsMobile.isNotBlank(), shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)) {
                        Text("发送验证码", fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = smsCode, onValueChange = setSmsCode, singleLine = true,
                        placeholder = { Text("验证码", fontSize = 12.sp) }, modifier = Modifier.weight(1f))
                    Button(onClick = onLoginSms, enabled = !busy && smsCode.isNotBlank(), shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)) {
                        Text("登录", fontSize = 12.sp)
                    }
                }
            }
            else -> {
                Text("账号密码登录（星铁受限，仅原神/绝区零可用）。", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = pwdAccount, onValueChange = setPwdAccount, singleLine = true,
                    placeholder = { Text("账号 / 手机号 / 邮箱", fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = pwdPassword, onValueChange = setPwdPassword, singleLine = true,
                    placeholder = { Text("密码", fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Button(onClick = onLoginPwd, enabled = !busy && pwdAccount.isNotBlank() && pwdPassword.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)) {
                    Text("登录", fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("其他登录方式：在「在微信小程序中打开」里完成微信登录后复制 Cookie 到上方粘贴。", color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp)
    } else {
        if (roles.isEmpty()) {
            Text("没有查询到可用的原神/绝区零角色（账号登录获取仅支持原神与绝区零）。", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
        } else {
            Text("选择要获取抽卡链接的角色：", color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            for (r in roles) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AppSurfaceHi)
                        .clickable(enabled = !busy) { onFetchLink(r) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${r.nickname.ifBlank { r.gameType }} · ${r.displayGame}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("${r.gameType} | ${r.regionName.ifBlank { r.region }} | Lv.${r.level}", color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(if (busy) "正在获取" else "获取链接", color = Accent, fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun AdbTab(
    ctx: Context, prefs: GachaPrefs, busy: Boolean, setBusy: (Boolean) -> Unit,
    setMsg: (Boolean, String) -> Unit, onLink: (String) -> Unit, refresh: () -> Unit
) {
    val pm = ctx.packageManager
    var method by remember { mutableStateOf(prefs.adbExecMethod) } // 0 Shizuku/Stellar 1 Root
    var compat by remember { mutableStateOf(prefs.adbCompat == 1) }
    var status by remember { mutableStateOf(GachaShell.statusOf(pm)) }
    var running by remember { mutableStateOf(GachaShell.running.value) }
    var link by remember { mutableStateOf(GachaShell.link.value) }
    var err by remember { mutableStateOf(GachaShell.error.value) }
    var hits by remember { mutableStateOf(GachaShell.hits.value) }
    val manager = if (method == 1) "Root" else GachaShell.managerLabel(pm)
    val version = remember(method, status) { if (method == 1) "" else GachaShell.managerVersion(pm) }

    // 定时刷新状态（Shizuku 授权是异步的）
    LaunchedEffect(Unit) {
        while (true) {
            status = GachaShell.statusOf(pm)
            running = GachaShell.running.value
            link = GachaShell.link.value
            err = GachaShell.error.value
            hits = GachaShell.hits.value
            if (link != null) onLink(link!!)
            delay(800)
        }
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppSurfaceHi).padding(12.dp)) {
        Text(
            when {
                running -> "$manager · 正在监听"
                method == 1 -> "Root 模式"
                status == 3 -> "$manager · 已授权"
                status == 2 -> "$manager · 未授权"
                status == 1 -> "$manager · 未启动"
                else -> "$manager · 未安装"
            },
            color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium
        )
        if (version.isNotBlank()) Text("版本 $version", color = TextSecondary, fontSize = 11.sp)
        err?.let { Text(it, color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val start = when {
                running -> "停止获取" to { GachaCaptureService.stop(ctx); GachaShell.running.value = false }
                method == 1 -> "开始获取" to {
                    if (!GachaShell.hasRoot()) { setMsg(false, "未获取到 Root 权限") } else GachaCaptureService.start(ctx, useRoot = true, compatibility = compat)
                }
                status == 3 -> "开始获取" to { GachaCaptureService.start(ctx, useRoot = false, compatibility = compat) }
                status == 2 -> "授权" to { GachaShell.requestPermission() }
                status == 1 -> "前往 $manager" to {
                    runCatching {
                        ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(GachaShell.managerPackage(pm) ?: "")
                            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                else -> "安装 Shizuku" to {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.coolapk.com/apk/moe.shizuku.privileged.api")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            Button(onClick = { start.second() }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)) {
                Text(start.first, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (method == 0) "执行方式：Shizuku/Stellar" else "执行方式：Root",
                color = TextSecondary, fontSize = 11.sp,
                modifier = Modifier.clickable { method = 1 - method; prefs.adbExecMethod = method; prefs.save() }
            )
            Text(
                if (compat) "兼容模式：开" else "兼容模式：关",
                color = if (compat) Accent else TextSecondary, fontSize = 11.sp,
                modifier = Modifier.clickable { compat = !compat; prefs.adbCompat = if (compat) 1 else 0; prefs.save() }
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("用法：开始获取后，在游戏内打开一次抽卡历史页面，链接会自动出现。", color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp)
        if (hits > 0 && link != null) {
            Spacer(Modifier.height(4.dp))
            Text("已命中 $hits 次，链接：${link!!.take(60)}…", color = Accent, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CloudTab(ctx: Context, onLink: (String) -> Unit, onError: (String) -> Unit) {
    var webUrl by remember { mutableStateOf<String?>(null) }
    var webTitle by remember { mutableStateOf("") }
    if (webUrl != null) {
        GachaWebScreen(
            url = webUrl!!, title = webTitle, cloud = true,
            onBack = { webUrl = null },
            onCaptured = { u -> GachaLinks.publish(u, LinkSource.CLOUD); onLink(u) }
        )
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppSurfaceHi).padding(12.dp)) {
        Text("云游戏获取", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        Text("进入云游戏后在网页里打开抽卡历史页，命中后链接会自动出现并直接分析。", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(8.dp))
        for ((_, pair) in CLOUD_GAMES) {
            val (name, url) = pair
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White)
                    .clickable { webTitle = name; webUrl = url }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(name, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("进入", color = Accent, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ManualLinkRow(ctx: Context, onLink: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = text, onValueChange = { text = it }, singleLine = false,
            placeholder = { Text("粘贴 https://...gacha...authkey... 链接", fontSize = 12.sp) },
            modifier = Modifier.weight(1f).heightIn(max = 110.dp)
        )
        Button(
            onClick = {
                val u = text.trim()
                if (u.startsWith("http")) { onLink(u); text = "" }
            },
            enabled = text.trim().startsWith("http"), shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
        ) { Text("分析", fontSize = 12.sp) }
    }
}

private fun openWeChat(ctx: Context) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WECHAT_APP_PATH)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
