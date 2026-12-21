package com.gameshelper.app.ui.screens

import android.graphics.Bitmap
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
import com.gameshelper.app.ui.components.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.MysImporter
import com.gameshelper.app.hsr.MysSession
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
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

@Composable
fun MysImportScreen(
    rosterStore: RosterStore,
    mysSession: MysSession,
    onBack: () -> Unit
) {
    var ver by remember { mutableStateOf(0) }
    var tab by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var msgOk by remember { mutableStateOf(true) }
    var outcome by remember { mutableStateOf<MysImporter.ImportOutcome?>(null) }
    var captcha by remember { mutableStateOf<MysImporter.CaptchaChallenge?>(null) }
    var pendingRisk by remember { mutableStateOf<MysImporter.ImportOutcome?>(null) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var dataReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { HsrData.ensure(ctx) }
        dataReady = true
    }
    if (!dataReady) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Accent)
        }
        return
    }

    // 扫码状态
    var qrImg by remember { mutableStateOf<ImageBitmap?>(null) }
    var qrTicket by remember { mutableStateOf<String?>(null) }
    var qrStatus by remember { mutableStateOf("") }

    // Cookie / UID
    var cookieText by remember { mutableStateOf("") }
    var uidInput by remember { mutableStateOf("") }

    fun refreshSession() {
        ver++
    }

    fun runImport(uid: String) {
        if (busy) return
        busy = true; msg = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { MysImporter.fetchShowcase(uid) }
            busy = false; msgOk = r.ok; msg = r.message
            if (r.ok) outcome = r
        }
    }

    fun runImportAll(challengeToken: String = "") {
        if (busy) return
        busy = true; msg = null
        scope.launch {
            val devId = mysSession.deviceId.ifBlank { MysImporter.currentDeviceId }
            val devFp = mysSession.deviceFp.ifBlank { MysImporter.currentDeviceFp }
            val r = withContext(Dispatchers.IO) {
                MysImporter.fetchOwnedCharacters(
                    mysSession.cookies, mysSession.roleUid,
                    mysSession.region.ifBlank { "prod_gf_cn" },
                    devId, devFp, challengeToken
                )
            }
            // 10035 / 1034：战绩接口风控 → 应用内拉起米游社官方极验让用户自己过
            if (!r.ok && (r.riskCode == 10035 || r.riskCode == 1034)) {
                msgOk = false; msg = "米游社要求人机验证，正在打开验证页…"
                val c = withContext(Dispatchers.IO) {
                    MysImporter.createRecordCaptcha(
                        mysSession.cookies, r.traceId,
                        r.riskPath.ifBlank { MysImporter.RECORD_CAPTCHA_PATH },
                        devId, devFp
                    )
                }
                busy = false
                c.onSuccess { ch -> pendingRisk = r; captcha = ch; msg = null }
                    .onFailure { msgOk = false; msg = "获取人机验证失败：${it.message}" }
                return@launch
            }
            busy = false; msgOk = r.ok; msg = r.message
            if (r.ok) outcome = r
        }
    }

    // 轮询扫码结果
    LaunchedEffect(qrTicket) {
        val tk = qrTicket ?: return@LaunchedEffect
        while (qrImg != null && qrTicket == tk) {
            delay(2000)
            val r = withContext(Dispatchers.IO) { MysImporter.pollQr(tk) }
            if (r.done) {
                mysSession.cookies = r.cookies
                mysSession.uid = r.cookies["ltuid_v2"] ?: r.cookies["ltuid"] ?: ""
                val role = withContext(Dispatchers.IO) { MysImporter.fetchHsrRole(r.cookies) }
                role.onSuccess {
                    mysSession.roleUid = it.roleUid; mysSession.region = it.region; mysSession.nickname = it.nickname
                    mysSession.deviceId = MysImporter.currentDeviceId
                    mysSession.deviceFp = MysImporter.currentDeviceFp
                    mysSession.save()
                    qrImg = null; qrTicket = null
                    msgOk = true; msg = "登录成功：${it.nickname}（星铁 UID ${it.roleUid}，Lv.${it.level}）"
                    refreshSession()
                }.onFailure {
                    mysSession.deviceId = MysImporter.currentDeviceId
                    mysSession.deviceFp = MysImporter.currentDeviceFp
                    mysSession.save()
                    qrImg = null; qrTicket = null
                    msgOk = false
                    msg = "米游社登录成功，但查星铁角色失败：${it.message}"
                    refreshSession()
                }
                break
            }
            if (r.expired) {
                qrImg = null; qrTicket = null
                qrStatus = r.message.ifBlank { "二维码已过期" }
                break
            }
            if (r.message.isNotBlank()) qrStatus = r.message
        }
    }
    DisposableEffect(Unit) { onDispose { qrTicket = null; qrImg = null } }

    val cap = captcha
    if (cap != null) {
        RecordCaptchaScreen(
            gt = cap.gt,
            challenge = cap.challenge,
            newCaptcha = cap.newCaptcha,
            onCancel = { captcha = null; msgOk = true; msg = "已取消人机验证" },
            onVerified = { json ->
                captcha = null
                busy = true; msg = "正在校验验证结果…"
                scope.launch {
                    val risk = pendingRisk
                    val devId = mysSession.deviceId.ifBlank { MysImporter.currentDeviceId }
                    val devFp = mysSession.deviceFp.ifBlank { MysImporter.currentDeviceFp }
                    val r = withContext(Dispatchers.IO) {
                        MysImporter.verifyRecordCaptcha(
                            mysSession.cookies, json,
                            risk?.traceId.orEmpty(),
                            risk?.riskPath?.ifBlank { MysImporter.RECORD_CAPTCHA_PATH } ?: MysImporter.RECORD_CAPTCHA_PATH,
                            devId, devFp
                        )
                    }
                    busy = false
                    r.onSuccess { token ->
                        msgOk = true; msg = "验证通过，正在重新读取全部角色…"
                        runImportAll(token)
                    }.onFailure { err ->
                        msgOk = false; msg = "人机验证未通过：${err.message}"
                    }
                }
            }
        )
        return
    }

    Column(Modifier.fillMaxWidth()) {
        ScreenTopBar("米游社导入", onBack = onBack, trailing = {
            if (mysSession.cookies.isNotEmpty()) {
                TextButton(onClick = {
                    mysSession.logout(); refreshSession(); qrImg = null; qrTicket = null; msg = "已退出米游社登录"
                    msgOk = true
                }) { Text("退出登录", color = TextSecondary, fontSize = 13.sp) }
            }
        })
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
            // 当前登录态
            val logged = mysSession.cookies.isNotEmpty()
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppSurfaceHi).padding(12.dp)
            ) {
                if (logged) {
                    Text(
                        "已登录米游社" + if (mysSession.nickname.isNotBlank()) "：${mysSession.nickname}（星铁 UID ${mysSession.roleUid.ifBlank { "未查到" }}）" else "（米游社 uid ${mysSession.uid}）",
                        color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium
                    )
                } else {
                    Text("未登录米游社", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text("扫码登录或粘贴 Cookie 后，会自动读取你绑定的崩坏：星穹铁道 UID。", color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
                if (logged && mysSession.roleUid.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { runImport(mysSession.roleUid) }, enabled = !busy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                        ) { Text(if (busy) "读取中…" else "展柜角色（含遗器）", fontSize = 12.sp) }
                        Button(
                            onClick = { runImportAll() }, enabled = !busy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                        ) { Text(if (busy) "读取中…" else "全部角色（含遗器）", fontSize = 12.sp) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            // 方式切换
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf("扫码登录", "粘贴 Cookie", "UID 直查")
                for ((i, t) in tabs.withIndex()) {
                    val sel = tab == i
                    Text(
                        t, color = if (sel) Color.White else TextPrimary, fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) Accent else AppSurfaceHi)
                            .clickable { tab = i; msg = null }
                            .padding(vertical = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            when (tab) {
                0 -> {
                    Text("用米游社 App 扫描二维码并确认登录。", color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    if (qrImg != null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = qrImg!!, contentDescription = "米游社登录二维码",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(220.dp).clip(RoundedCornerShape(10.dp))
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(qrStatus.ifBlank { "等待扫码…" }, color = Accent, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = { qrTicket = null; qrImg = null; qrStatus = "" }) { Text("取消", color = TextSecondary) }
                    } else {
                        Button(
                            onClick = {
                                if (busy) return@Button
                                busy = true; msg = null; qrStatus = ""
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { MysImporter.createQr() }
                                    busy = false
                                    r.onSuccess {
                                        qrImg = qrBitmap(it.url); qrTicket = it.ticket; qrStatus = "等待扫码…"
                                        // 若 cookie 或 URL 过长，QR 仍然可用
                                    }.onFailure { msgOk = false; msg = "生成二维码失败：${it.message}" }
                                }
                            },
                            enabled = !busy,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                        ) { Text(if (busy) "生成中…" else "生成登录二维码", fontSize = 13.sp) }
                    }
                }
                1 -> {
                    Text(
                        "在浏览器登录米游社后，从开发者工具任意请求的 Cookie 请求头复制一段粘贴进来（至少包含 ltoken_v2 与 ltuid_v2；老 Cookie 含 ltoken / ltuid 也可）。",
                        color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cookieText, onValueChange = { cookieText = it },
                        placeholder = { Text("例如：ltuid_v2=123456789; ltoken_v2=v2_xxx...", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 160.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (busy) return@Button
                            val cookies = MysImporter.parseCookieText(cookieText)
                            if (cookies.isEmpty()) { msgOk = false; msg = "没有解析到 Cookie（应为 k=v; k=v 或 JSON）"; return@Button }
                            busy = true; msg = null
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { MysImporter.fetchHsrRole(cookies) }
                                busy = false
                                r.onSuccess {
                                    mysSession.cookies = cookies
                                    mysSession.uid = cookies["ltuid_v2"] ?: cookies["ltuid"] ?: ""
                                    mysSession.roleUid = it.roleUid; mysSession.region = it.region; mysSession.nickname = it.nickname
                                    mysSession.deviceId = MysImporter.currentDeviceId
                                    mysSession.deviceFp = MysImporter.currentDeviceFp
                                    mysSession.save()
                                    cookieText = ""
                                    msgOk = true; msg = "Cookie 有效：${it.nickname}（星铁 UID ${it.roleUid}，Lv.${it.level}）"
                                    refreshSession()
                                }.onFailure {
                                    msgOk = false; msg = "Cookie 验证失败：${it.message}"
                                }
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                    ) { Text(if (busy) "验证中…" else "保存并验证 Cookie", fontSize = 13.sp) }
                }
                else -> {
                    Text(
                        "不需要登录：输入星铁 UID，只能读取游戏内角色展柜里的角色（数据来自 enka.network，通常只有几个）。想导入全部角色，请用上方扫码或 Cookie 登录后点「全部角色」。",
                        color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = uidInput,
                            onValueChange = { s -> if (s.length <= 12 && s.all { it.isDigit() }) uidInput = s },
                            singleLine = true,
                            placeholder = { Text("星铁 UID（9–10 位）", fontSize = 13.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { runImport(uidInput.trim()) },
                            enabled = !busy && uidInput.length >= 8,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                        ) { Text(if (busy) "读取中…" else "读取展柜", fontSize = 13.sp) }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            if (busy && tab != 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("请求中…", color = TextSecondary, fontSize = 12.sp)
                }
            }
            msg?.let {
                Text(it, color = if (msgOk) Green else Danger, fontSize = 12.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // 导入预览
    outcome?.let { oc ->
        AlertDialog(
            onDismissRequest = { outcome = null },
            title = { Text("待导入角色（${oc.characters.size}）") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    for (c in oc.characters) {
                        val ch = HsrData.character(c.id)
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                            WikiIcon(
                                path = HsrData.characterIconPath(id = c.id, name = ch?.name),
                                width = 40.dp, height = 40.dp,
                                placeholderText = ch?.name?.take(1) ?: "角",
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${ch?.name ?: c.id}  Lv.${c.level}  E${c.eidolon}",
                                    color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium
                                )
                                val cone = c.lightcone?.let { HsrData.lightcone(it.id)?.name + " 叠${it.superimpose}" } ?: "无光锥"
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val coneIcon = c.lightcone?.let { HsrData.lightconeIconPath(it.id) } ?: ""
                                    if (coneIcon.isNotBlank()) {
                                        WikiIcon(path = coneIcon, width = 22.dp, height = 22.dp, placeholderText = "锥", shape = RoundedCornerShape(5.dp), fit = true)
                                        Spacer(Modifier.width(5.dp))
                                    }
                                    Text(cone, color = TextSecondary, fontSize = 11.sp)
                                }
                                val relicCnt = c.relics.size
                                val main = c.relics.values.joinToString("  ") { r ->
                                    val md = HsrData.piece(r.pieceId)?.let { p -> HsrData.mainAffixes[p.mainGroup]?.get(r.mainAffix) }
                                    if (md != null) HsrStats.typeLabel(md.type) else ""
                                }
                                if (c.relics.isNotEmpty()) {
                                    Spacer(Modifier.height(3.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        for (r in c.relics.values.take(6)) {
                                            val pc = HsrData.piece(r.pieceId)
                                            val ip = HsrData.relicPieceIconPath(pc)
                                            if (ip.isNotBlank()) {
                                                WikiIcon(path = ip, width = 24.dp, height = 24.dp, placeholderText = "遗", shape = RoundedCornerShape(6.dp), fit = true)
                                            }
                                        }
                                    }
                                }
                                Text("遗器 $relicCnt 件  行迹 ${c.traces.size} 节点  技能 ${c.skills.values.joinToString("/")}",
                                    color = TextSecondary, fontSize = 11.sp)
                                if (main.isNotBlank()) Text("主词条：$main", color = Dim, fontSize = 11.sp)
                            }
                        }
                    }
                    if (oc.skipped > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text("有 ${oc.skipped} 名角色本工具数据未收录，已跳过。", color = Dim, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("导入会按 UID 覆盖同名角色现有配置（含光锥、遗器、行迹、技能等级）。", color = Dim, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    var n = 0
                    for (c in oc.characters) { rosterStore.put(c); n++ }
                    outcome = null
                    msgOk = true; msg = "已导入 $n 名角色"
                    refreshSession()
                }) { Text("导入到这 ${oc.characters.size} 名角色", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { outcome = null }) { Text("取消", color = TextSecondary) } }
        )
    }
}
