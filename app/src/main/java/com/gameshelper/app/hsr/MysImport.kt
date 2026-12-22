package com.gameshelper.app.hsr

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.random.Random

/** 米游社登录态（扫码或粘贴 Cookie 后保存） */
class MysSession(ctx: Context) {
    private val file = File(ctx.applicationContext.filesDir, "hsr_mys.json")
    var cookies: Map<String, String> = emptyMap()
    var uid: String = ""        // 米游社账号 uid（ltuid_v2）
    var roleUid: String = ""    // 星铁角色 UID
    var region: String = ""     // 区服，如 prod_gf_cn
    var nickname: String = ""
    var deviceId: String = ""   // 扫码登录用的设备 ID（avatar/info 要求同一组）
    var deviceFp: String = ""   // 扫码登录用的设备指纹

    @Synchronized
    fun load() {
        if (!file.exists()) return
        runCatching {
            val o = JSONObject(file.readText())
            val m = LinkedHashMap<String, String>()
            o.optJSONObject("cookies")?.let { c ->
                val ks = c.keys()
                while (ks.hasNext()) { val k = ks.next(); m[k] = c.optString(k) }
            }
            cookies = m
            uid = o.optString("uid")
            roleUid = o.optString("roleUid")
            region = o.optString("region")
            nickname = o.optString("nickname")
            deviceId = o.optString("deviceId")
            deviceFp = o.optString("deviceFp")
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val o = JSONObject()
            val c = JSONObject(); cookies.forEach { (k, v) -> c.put(k, v) }
            o.put("cookies", c); o.put("uid", uid); o.put("roleUid", roleUid); o.put("region", region); o.put("nickname", nickname)
            o.put("deviceId", deviceId); o.put("deviceFp", deviceFp)
            file.writeText(o.toString())
        }
    }

    @Synchronized
    fun logout() {
        cookies = emptyMap(); uid = ""; roleUid = ""; region = ""; nickname = ""
        deviceId = ""; deviceFp = ""
        runCatching { if (file.exists()) file.delete() }
    }
}

object MysImporter {
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    // ===== 复刻绯绯狐工具箱原版（src/miyoushe/qr.rs）+ 开源 fewards 方案 =====
    // App 通道扫码 → SToken → ma-cn-session/app/exchange 换 ltoken_v2/cookie_token_v2
    private const val APP_ID = "bll8iq97cem8"
    private const val BBS_VERSION = "2.106.2"
    private const val QR_APP_VERSION = "2.102.1"
    private const val EXCHANGE_APP_VERSION = "2.118.1"
    private const val SDK_VERSION = "2.44.0"
    // 角色查询头沿用 BBS 版本（原版 2.106.2），client_type=5
    private const val APP_VERSION = BBS_VERSION
    private const val CLIENT_TYPE = "5"
    private const val PASSPORT_APP_UA = "Mozilla/5.0 miHoYoBBS/$QR_APP_VERSION Capture/2.2.0"
    private const val DS_SALT_X4 = "xV8v4Qu54lUKrEYFZkJhB8cuOh9Asafs"
    private const val DS_SALT_EXCHANGE = "JwYDpKvLj6MrMqqYU6jTKF17KNO2PXoS"
    private const val DS_SALT = "idMMaGYmVgPzh3wxmWudUXKUPGidO7GM" // BBS DS2，角色查询用
    // 战绩接口（avatar/info 与风控验证）使用网页端版本号与对应请求头，salt 仍为 DS_SALT_X4
    private const val RECORD_WEB_VERSION = "2.112.0"
    private const val QR_FETCH_URL = "https://passport-api.mihoyo.com/account/ma-cn-passport/app/createQRLogin"
    private const val QR_QUERY_URL = "https://passport-api.mihoyo.com/account/ma-cn-passport/app/queryQRLoginStatus"
    private const val EXCHANGE_URL = "https://passport-api.mihoyo.com/account/ma-cn-session/app/exchange"
    // 每次扫码会话的设备标识（fewards DsSign.deviceFp：md5(seed)前8 + 32位hex = 40位）
    private var deviceId: String = randomDeviceId()
    private var deviceFp: String = randomDeviceFp(deviceId)
    private fun randomDeviceId(): String = java.util.UUID.randomUUID().toString().lowercase()
    private fun randomDeviceFp(seed: String): String {
        val base = MessageDigest.getInstance("MD5").digest(seed.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }.take(8)
        val extra = (0 until 32).joinToString("") { "0123456789abcdef"[(0..15).random()].toString() }
        return base + extra
    }

    /** 当前扫码会话的设备标识（供登录成功后写入 MysSession） */
    val currentDeviceId: String get() = deviceId
    val currentDeviceFp: String get() = deviceFp


    data class HttpResult(val code: Int, val text: String, val setCookies: List<String>, val traceId: String = "")

    data class CaptchaChallenge(val gt: String, val challenge: String, val newCaptcha: Boolean)

    data class QrTicket(val url: String, val ticket: String)

    data class QrPoll(val done: Boolean, val expired: Boolean, val cookies: Map<String, String> = emptyMap(), val message: String = "")

    data class MysRole(val roleUid: String, val region: String, val nickname: String, val level: Int)

    data class ImportOutcome(
        val ok: Boolean,
        val message: String,
        val characters: List<RosterCharacter> = emptyList(),
        val skipped: Int = 0,
        /** 非 0 表示战绩接口触发风控：10035 / 1034 可走人机验证，10041 为账号限制。 */
        val riskCode: Int = 0,
        val traceId: String = "",
        val riskPath: String = ""
    )

    private fun http(method: String, url: String, headers: Map<String, String>, body: String? = null): HttpResult {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.instanceFollowRedirects = true
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) {
            c.doOutput = true
            if (headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
                c.setRequestProperty("Content-Type", "application/json")
            }
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else (c.errorStream ?: c.inputStream)
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        val setCookies = c.headerFields.entries
            .filter { it.key != null && it.key.equals("Set-Cookie", ignoreCase = true) }
            .flatMap { it.value }
        val traceId = c.headerFields.entries
            .firstOrNull { it.key != null && it.key.equals("x-trace-id", ignoreCase = true) }
            ?.value?.firstOrNull().orEmpty()
        c.disconnect()
        return HttpResult(code, text, setCookies, traceId)
    }

    /** DS2：t,r,md5(salt=...&t=...&r=...)，取自开源米游社客户端实现 */
    private fun ds(): String {
        val t = System.currentTimeMillis() / 1000
        val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
        val r = (0 until 6).joinToString("") { alphabet[Random.nextInt(alphabet.length)].toString() }
        val raw = "salt=$DS_SALT&t=$t&r=$r"
        val hash = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "$t,$r,$hash"
    }

    /** DS X4：passport App 通道扫码请求签名，md5(salt=...&t=...&r=...&b=<body>&q=) */
    private fun dsX4(body: String, query: String = ""): String {
        val t = System.currentTimeMillis() / 1000
        val r = (100000..200000).random().toString()
        val raw = "salt=$DS_SALT_X4&t=$t&r=$r&b=$body&q=$query"
        val hash = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "$t,$r,$hash"
    }

    /** DS exchange：ma-cn-session/app/exchange 换票签名，签名与发包必须共用同一段 body */
    private fun dsExchange(body: String): String {
        val t = System.currentTimeMillis() / 1000
        val r = (100001..200000).random().toString()
        val raw = "salt=$DS_SALT_EXCHANGE&t=$t&r=$r&b=$body&q="
        val hash = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "$t,$r,$hash"
    }

    private fun cookieHeader(cookies: Map<String, String>): String =
        cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

    /** 从 Set-Cookie 头提取 name=value 到 map */
    private fun mergeSetCookies(cookies: MutableMap<String, String>, setCookies: List<String>) {
        for (sc in setCookies) {
            val first = sc.substringBefore(';')
            val idx = first.indexOf('=')
            if (idx <= 0) continue
            val k = first.substring(0, idx).trim()
            val v = first.substring(idx + 1).trim()
            if (k.isNotEmpty() && v.isNotEmpty()) cookies[k] = v
        }
    }

    /** App 通道 tokens 数组里的单个 token：token_type 1=stoken 2=ltoken 4=cookie_token */
    private fun storeQrToken(cookies: MutableMap<String, String>, token: JSONObject) {
        val value = token.optString("token")
        if (value.isBlank()) return
        val type = if (token.has("token_type")) token.optInt("token_type")
        else when (token.optString("name")) {
            "stoken" -> 1; "ltoken" -> 2; "cookie_token" -> 4; else -> -1
        }
        val name = when (type) { 1 -> "stoken"; 2 -> "ltoken"; 4 -> "cookie_token"; else -> return }
        cookies[if (value.startsWith("v2_")) "${name}_v2" else name] = value
    }

    // ---------------- 扫码登录（App 通道，复刻原版 qr.rs + fewards） ----------------

    /** App 通道扫码请求头（client_type=3，DS X4，body 参与签名） */
    private fun qrHeaders(body: String): Map<String, String> = mapOf(
        "User-Agent" to PASSPORT_APP_UA,
        "Accept" to "*/*",
        "Accept-Language" to "zh-cn",
        "x-rpc-client_type" to "3",
        "x-rpc-app_version" to QR_APP_VERSION,
        "x-rpc-device_id" to deviceId,
        "x-rpc-device_fp" to deviceFp,
        "x-rpc-game_biz" to "bbs_cn",
        "x-rpc-app_id" to APP_ID,
        "x-rpc-sdk_version" to QR_APP_VERSION,
        "x-rpc-device_model" to "Mi 6",
        "x-rpc-device_name" to "Xiaomi MI 6",
        "x-rpc-account_version" to QR_APP_VERSION,
        "DS" to dsX4(body),
        "Content-Type" to "application/json; charset=UTF-8"
    )

    fun createQr(): Result<QrTicket> = runCatching {
        deviceId = randomDeviceId(); deviceFp = randomDeviceFp(deviceId)
        val body = "{}"
        val r = http("POST", QR_FETCH_URL, qrHeaders(body), body)
        val o = JSONObject(r.text)
        android.util.Log.d("MysImport", "QR create retcode=${o.optInt("retcode")} message=${o.optString("message")}")
        if (o.optInt("retcode", -1) != 0) error("生成二维码失败：${o.optString("message").ifBlank { "retcode ${o.optInt("retcode")}" }}")
        val d = o.optJSONObject("data") ?: error("二维码返回缺少 data")
        val url = d.optString("url")
        val ticket = d.optString("ticket").ifBlank { url.substringAfter("ticket=", "").substringBefore("&") }
        if (url.isBlank() || ticket.isBlank()) error("二维码返回缺少 url/ticket")
        QrTicket(url, ticket)
    }

    fun pollQr(ticket: String): QrPoll {
        val body = JSONObject().put("ticket", ticket).toString()
        val r = runCatching { http("POST", QR_QUERY_URL, qrHeaders(body), body) }
            .getOrNull() ?: return QrPoll(false, false, message = "网络错误，稍后重试")
        val o = runCatching { JSONObject(r.text) }.getOrNull() ?: return QrPoll(false, false, message = "响应异常")
        val rc = o.optInt("retcode", -1)
        if (rc == -3501 || rc == -3505) return QrPoll(false, true, message = "二维码已过期或已取消，请重新生成")
        if (rc != 0) {
            android.util.Log.d("MysImport", "QR query retcode=$rc message=${o.optString("message")}")
            return QrPoll(false, false, message = o.optString("message").ifBlank { "查询失败" })
        }
        val d = o.optJSONObject("data") ?: return QrPoll(false, false, message = "等待扫码…")
        when (d.optString("status").lowercase()) {
            "confirmed" -> {
                val userInfo = d.optJSONObject("user_info") ?: JSONObject()
                val cookies = LinkedHashMap<String, String>()
                mergeSetCookies(cookies, r.setCookies)
                // App 通道：凭据在 data.tokens 数组（fewards extractQrCredentials）
                d.optJSONArray("tokens")?.let { arr ->
                    for (i in 0 until arr.length()) (arr.opt(i) as? JSONObject)?.let { storeQrToken(cookies, it) }
                }
                d.optJSONObject("token")?.let { storeQrToken(cookies, it) }
                d.optJSONArray("cookies")?.let { arr ->
                    for (i in 0 until arr.length()) when (val item = arr.opt(i)) {
                        is String -> mergeSetCookies(cookies, listOf(item))
                        is JSONObject -> storeQrToken(cookies, item)
                    }
                }
                d.optString("cookie").takeIf { it.isNotBlank() }?.let { mergeSetCookies(cookies, listOf(it)) }
                val stoken = cookies["stoken_v2"].orEmpty().ifBlank { cookies["stoken"].orEmpty() }
                val mid = cookies["account_mid_v2"].orEmpty().ifBlank { cookies["ltmid_v2"].orEmpty() }
                    .ifBlank { cookies["mid"].orEmpty() }.ifBlank { userInfo.optString("mid") }
                val aid = cookies["account_id_v2"].orEmpty().ifBlank { cookies["account_id"].orEmpty() }
                    .ifBlank { cookies["ltuid_v2"].orEmpty() }.ifBlank { cookies["ltuid"].orEmpty() }
                    .ifBlank { cookies["stuid"].orEmpty() }.ifBlank { userInfo.optString("aid") }
                android.util.Log.d(
                    "MysImport",
                    "QR confirmed data=${d.toString().take(600)} cookieKeys=${cookies.keys} aid=$aid mid=${mid.take(6)} stoken=${stoken.take(6)}"
                )
                if (stoken.isBlank() || aid.isBlank())
                    return QrPoll(false, false, message = "扫码结果缺少凭证，请重试")
                // App 通道只下发 SToken，用官方 exchange 换 ltoken_v2 / cookie_token_v2
                cookies["stuid"] = aid
                cookies["account_id"] = aid
                cookies["account_id_v2"] = aid
                cookies["ltuid"] = aid
                cookies["ltuid_v2"] = aid
                cookies["mid"] = mid
                cookies["account_mid_v2"] = mid
                cookies["ltmid_v2"] = mid
                cookies["stoken"] = stoken
                cookies["stoken_v2"] = stoken
                exchangeWebCookie(cookies, stoken, aid, mid)
                return QrPoll(true, false, cookies, "登录成功")
            }
            "scanned", "scannedwaitingconfirmation" -> return QrPoll(false, false, message = "已扫码，请在手机上确认")
            "expired" -> return QrPoll(false, true, message = "二维码已过期，请重新生成")
            else -> return QrPoll(false, false, message = "等待扫码…")
        }
    }

    /** 用 SToken 换 V2 凭据：dstTokenType=2 → ltoken_v2，=4 → cookie_token_v2 */
    private fun exchangeToken(stoken: String, mid: String, dstTokenType: Int): String? {
        for (midFirst in listOf(false, true)) {
            val body = if (midFirst)
                "{\"mid\":\"$mid\",\"dst_token_type\":$dstTokenType,\"src_token\":{\"token_type\":1,\"token\":\"$stoken\"}}"
            else
                "{\"dst_token_type\":$dstTokenType,\"src_token\":{\"token\":\"$stoken\",\"token_type\":1},\"mid\":\"$mid\"}"
            val h = mapOf(
                "Content-Type" to "application/json; charset=UTF-8",
                "DS" to dsExchange(body),
                "Accept" to "application/json",
                "User-Agent" to "okhttp/4.9.3",
                "x-rpc-app_id" to APP_ID,
                "x-rpc-client_type" to "2",
                "x-rpc-device_id" to deviceId,
                "x-rpc-device_fp" to deviceFp,
                "x-rpc-device_name" to "Xiaomi MI 6",
                "x-rpc-device_model" to "Mi 6",
                "x-rpc-sys_version" to "12",
                "x-rpc-game_biz" to "bbs_cn",
                "x-rpc-app_version" to EXCHANGE_APP_VERSION,
                "x-rpc-sdk_version" to SDK_VERSION,
                "x-rpc-account_version" to SDK_VERSION
            )
            val o = runCatching { JSONObject(http("POST", EXCHANGE_URL, h, body).text) }.getOrNull() ?: continue
            val rc = o.optInt("retcode", -1)
            if (rc == 0) {
                val token = o.optJSONObject("data")?.optJSONObject("token")?.optString("token").orEmpty()
                if (token.isNotBlank()) return token
            }
            if (rc == -100 || rc == -3260 || rc == -464 || rc == 1002) return null
        }
        return null
    }

    /** 换出 ltoken_v2 + cookie_token_v2 写入 cookies（换不到不覆盖已有值） */
    private fun exchangeWebCookie(cookies: LinkedHashMap<String, String>, stoken: String, stuid: String, mid: String) {
        exchangeToken(stoken, mid, 2)?.let { cookies["ltoken_v2"] = it; cookies["ltoken"] = it }
        exchangeToken(stoken, mid, 4)?.let { cookies["cookie_token_v2"] = it; cookies["cookie_token"] = it }
        android.util.Log.d("MysImport", "exchange done ltoken=${cookies.containsKey("ltoken_v2")} cookieToken=${cookies.containsKey("cookie_token_v2")}")
    }

    // ---------------- Cookie 解析 ----------------

    /** 解析粘贴的 Cookie：支持 "a=b; c=d"、JSON {"cookies":{...}} 或 {"ltuid_v2":..} */
    fun parseCookieText(text: String): Map<String, String> {
        val t = text.trim()
        if (t.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        if (t.startsWith("{")) {
            val o = runCatching { JSONObject(t) }.getOrNull() ?: return emptyMap()
            val src = o.optJSONObject("cookies") ?: o
            val ks = src.keys()
            while (ks.hasNext()) { val k = ks.next(); val v = src.optString(k); if (v.isNotBlank()) out[k] = v }
            return out
        }
        for (part in t.split(";", "\n")) {
            val p = part.trim()
            val idx = p.indexOf('=')
            if (idx <= 0) continue
            val k = p.substring(0, idx).trim()
            val v = p.substring(idx + 1).trim()
            if (k.isNotEmpty() && v.isNotEmpty()) out[k] = v
        }
        return out
    }

    // ---------------- 查询星铁 UID ----------------

    fun fetchHsrRole(cookies: Map<String, String>): Result<MysRole> = runCatching {
        val uid = cookies["ltuid_v2"] ?: cookies["ltuid"] ?: cookies["account_id_v2"] ?: error("Cookie 里缺少 ltuid_v2 / ltuid")
        fun headers() = mapOf(
            "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 miHoYoBBS/$APP_VERSION",
            "Referer" to "https://www.miyoushe.com/",
            "x-rpc-client_type" to CLIENT_TYPE,
            "x-rpc-app_version" to APP_VERSION,
            "x-rpc-device_id" to deviceId,
            "DS" to ds(),
            "Cookie" to cookieHeader(cookies)
        )
        // 开源方案：优先 miyoushe 域名，回退 mihoyo 域名，game_biz=hkrpg_cn
        val roleUrls = listOf(
            "https://api-takumi.miyoushe.com/binding/api/getUserGameRolesByCookie?game_biz=hkrpg_cn",
            "https://api-takumi.mihoyo.com/binding/api/getUserGameRolesByCookie?game_biz=hkrpg_cn"
        )
        var lastMessage = ""
        for (url in roleUrls) {
            val r = runCatching { http("GET", url, headers()) }.getOrNull() ?: continue
            val o = runCatching { JSONObject(r.text) }.getOrNull() ?: continue
            if (o.optInt("retcode") != 0) {
                lastMessage = o.optString("message").ifBlank { "接口返回 ${o.optInt("retcode")}" }
                continue
            }
            val list = o.optJSONObject("data")?.optJSONArray("list") ?: continue
            for (i in 0 until list.length()) {
                val it = list.optJSONObject(i) ?: continue
                val roleUid = it.optString("game_uid").ifBlank { it.optString("game_role_id") }
                if (roleUid.isBlank()) continue
                val biz = it.optString("game_biz")
                if (biz.isNotBlank() && biz != "hkrpg_cn") continue
                val gid = it.optInt("game_id", 0)
                if (gid != 0 && gid != 6) continue
                return@runCatching MysRole(
                    roleUid = roleUid,
                    region = it.optString("region", "prod_gf_cn"),
                    nickname = it.optString("nickname"),
                    level = it.optInt("level")
                )
            }
        }
        // 兼容旧战绩接口（带 gids=6）
        val fb = http(
            "GET",
            "https://api-takumi-record.mihoyo.com/game_record/card/wapi/getGameRecordCard?uid=$uid&gids=6",
            headers()
        )
        val o = JSONObject(fb.text)
        if (o.optInt("retcode") != 0) {
            error(lastMessage.ifBlank { o.optString("message").ifBlank { "米游社接口返回 ${o.optInt("retcode")}" } })
        }
        val list = o.optJSONObject("data")?.optJSONArray("list") ?: error("没有查到战绩角色")
        for (i in 0 until list.length()) {
            val it = list.optJSONObject(i) ?: continue
            if (it.optInt("game_id") == 6 && it.optBoolean("has_role", true)) {
                return@runCatching MysRole(
                    roleUid = it.optString("game_role_id"),
                    region = it.optString("region", "prod_gf_cn"),
                    nickname = it.optString("nickname"),
                    level = it.optInt("level")
                )
            }
        }
        error("该账号没有绑定崩坏：星穹铁道角色")
    }

    /**
     * 登录态导入全部角色（复刻原版绯绯狐：战绩接口 avatar/info，一次返回全部角色 + 光锥 + 遗器）。
     * 需要米游社 Cookie + 设备指纹头 x-rpc-device_fp / x-rpc-device_id；10035 = 米游社风控需极验验证码。
     */
    fun fetchOwnedCharacters(
        cookies: Map<String, String>,
        roleUid: String,
        region: String,
        devId: String = deviceId,
        devFp: String = deviceFp,
        challengeToken: String = ""
    ): ImportOutcome {
        if (roleUid.isBlank()) return ImportOutcome(false, "没有星铁 UID，请先登录或粘贴 Cookie")
        val srv = region.ifBlank { "prod_gf_cn" }
        val query = "need_wiki=true&role_id=$roleUid&server=$srv"
        val url = "https://api-takumi-record.mihoyo.com/game_record/app/hkrpg/api/avatar/info?$query"
        val headers = LinkedHashMap<String, String>()
        headers.putAll(recordHeaders(query, "", cookies, devId, devFp))
        if (challengeToken.isNotBlank()) {
            // 验证通过后拿到的 challenge 令牌，重试原请求时带上（官方拼写 x-rpc-challenge；历史版本有 chellange 拼写，两个都带）
            headers["x-rpc-challenge"] = challengeToken
            headers["x-rpc-chellange"] = challengeToken
        }
        val resp = runCatching { http("GET", url, headers) }.getOrElse { return ImportOutcome(false, "网络错误：${it.message}") }
        val root = runCatching { JSONObject(resp.text) }.getOrNull()
            ?: return ImportOutcome(false, "战绩数据解析失败")
        val code = root.optInt("retcode", -1)
        if (code == 10041) return ImportOutcome(false, "米游社账号暂时被限制访问战绩（10041），请稍后再试", riskCode = code)
        if (code == 10035 || code == 1034)
            return ImportOutcome(
                false,
                "米游社战绩接口触发风控（$code），需要人机验证",
                riskCode = code, traceId = resp.traceId, riskPath = RECORD_CAPTCHA_PATH
            )
        if (code != 0) return ImportOutcome(false, root.optString("message").ifBlank { "战绩接口返回 $code" })
        val list = root.optJSONObject("data")?.optJSONArray("avatar_list")
            ?: return ImportOutcome(false, "没有读取到角色数据")

        val out = ArrayList<RosterCharacter>()
        var skipped = 0
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val id = normalizeAvatarId(o.optString("id"))
            val ch = HsrData.character(id) ?: run { skipped++; continue }
            val level = o.optInt("level", 80).coerceIn(1, 80)
            val eidolon = o.optInt("rank", 0).coerceIn(0, 6)

            val skills = LinkedHashMap<String, Int>()
            val traces = ArrayList<String>()
            var major = listOf(false, false, false)
            o.optJSONArray("skills")?.let { arr ->
                for (j in 0 until arr.length()) {
                    val s = arr.optJSONObject(j) ?: continue
                    val pid = s.optString("point_id")
                    val ptype = s.optInt("point_type", 0)
                    val lv = s.optInt("level", 0)
                    val activated = s.optBoolean("is_activated", true)
                    if (ptype == 1) {
                        if (activated && ch.statTraces.containsKey(pid)) traces += pid
                        continue
                    }
                    when (pid.takeLast(3)) {
                        "001" -> skills["basic"] = lv
                        "002" -> skills["skill"] = lv
                        "003" -> skills["ult"] = lv
                        "004" -> skills["talent"] = lv
                        "101", "102", "103" -> if (activated) {
                            val idx = pid.takeLast(3).last().digitToInt() - 1
                            if (idx in 0..2) { val m = major.toMutableList(); m[idx] = true; major = m }
                        }
                        else -> if (ch.statTraces.containsKey(pid) && activated) traces += pid
                    }
                }
            }
            if (traces.isEmpty()) traces += ch.statTraces.keys

            var cone: RosterLightcone? = null
            o.optJSONObject("equip")?.let { e ->
                val tid = e.optString("id")
                if (tid.isNotBlank() && HsrData.lightcones.containsKey(tid)) {
                    val clv = e.optInt("level", 80).coerceIn(1, 80)
                    cone = RosterLightcone(
                        id = tid, level = clv, promotion = defaultPromotion(clv),
                        superimpose = e.optInt("rank", 1).coerceIn(1, 5)
                    )
                }
            }

            val relics = LinkedHashMap<String, RosterRelic>()
            fun addRelics(arr: JSONArray?) {
                arr ?: return
                for (j in 0 until arr.length()) {
                    val r = arr.optJSONObject(j) ?: continue
                    val pid = r.optString("id")
                    val piece = HsrData.piece(pid) ?: continue
                    val mainType = propertyTypeToAffix(r.optJSONObject("main_property")?.optInt("property_type", 0) ?: 0)
                    val mainKey = mainType?.let { t ->
                        HsrData.mainAffixes[piece.mainGroup]?.entries?.firstOrNull { it.value.type == t }?.key
                    }
                    val subs = ArrayList<RosterSubAffix>()
                    val subGroup = HsrData.subAffixes[piece.subGroup]
                    if (subGroup != null) {
                        r.optJSONArray("properties")?.let { pa ->
                            for (k in 0 until pa.length()) {
                                val p = pa.optJSONObject(k) ?: continue
                                val t = propertyTypeToAffix(p.optInt("property_type", 0)) ?: continue
                                val ent = subGroup.entries.firstOrNull { it.value.type == t } ?: continue
                                val target = parseStatValue(p.optString("value"))
                                var bc = 1; var bs = 0; var bestErr = Double.MAX_VALUE
                                for (c in 1..6) for (s in 0..(2 * c)) {
                                    val v = ent.value.base * c + ent.value.step * s
                                    val e2 = kotlin.math.abs(v - target)
                                    if (e2 < bestErr) { bestErr = e2; bc = c; bs = s }
                                }
                                subs += RosterSubAffix(ent.key, bc, bs)
                            }
                        }
                    }
                    relics[piece.slot] = RosterRelic(
                        pieceId = pid, level = r.optInt("level", 0),
                        mainAffix = mainKey ?: "1", subAffixes = subs
                    )
                }
            }
            addRelics(o.optJSONArray("relics"))
            addRelics(o.optJSONArray("ornaments"))

            out += RosterCharacter(
                id = id, level = level, promotion = defaultPromotion(level), eidolon = eidolon,
                lightcone = cone, relics = relics, traces = traces.distinct(), majorTraces = major, skills = skills
            )
        }
        if (out.isEmpty()) return ImportOutcome(false, "战绩接口里没有可识别的角色（数据未收录）", skipped = skipped)
        return ImportOutcome(true, "全部角色读取成功：${out.size} 名（含遗器/光锥）", out, skipped)
    }

    // ---------------- 战绩接口风控：应用内人机验证（不破解，官方极验页面让用户自己过） ----------------

    /** 重试原战绩请求时用于 x-rpc-challenge_path 的路径（不含 query）。 */
    const val RECORD_CAPTCHA_PATH = "https://api-takumi-record.mihoyo.com/game_record/app/hkrpg/api/avatar/info"

    /** 创建验证：GET card/wapi/createVerification?is_high=true，返回 gt / challenge / new_captcha。 */
    fun createRecordCaptcha(
        cookies: Map<String, String>,
        traceId: String,
        challengePath: String = RECORD_CAPTCHA_PATH,
        devId: String = deviceId,
        devFp: String = deviceFp
    ): Result<CaptchaChallenge> = runCatching {
        val query = "is_high=true"
        val url = "https://api-takumi-record.mihoyo.com/game_record/app/card/wapi/createVerification?$query"
        val extra = HashMap<String, String>()
        extra["x-rpc-challenge_path"] = challengePath
        extra["x-rpc-challenge_game"] = "hkrpg"
        val headers = recordHeaders(query, "", cookies, devId, devFp, extra)
        val resp = http("GET", url, headers)
        val root = runCatching { JSONObject(resp.text) }.getOrNull()
            ?: error("验证接口返回异常")
        val code = root.optInt("retcode", -1)
        android.util.Log.d("MysImport", "createVerification retcode=$code msg=${root.optString("message")}")
        if (code != 0) error(root.optString("message").ifBlank { "创建验证失败（$code）" })
        val d = root.optJSONObject("data") ?: error("验证响应缺少 data")
        val gt = d.optString("gt")
        val ch = d.optString("challenge")
        if (gt.isBlank() || ch.isBlank()) error("验证响应缺少 gt / challenge")
        CaptchaChallenge(gt, ch, d.optBoolean("new_captcha", true))
    }

    /** 提交极验结果：POST card/wapi/verifyVerification，返回用于重试的 challenge 令牌。 */
    fun verifyRecordCaptcha(
        cookies: Map<String, String>,
        geetestJson: String,
        traceId: String,
        challengePath: String = RECORD_CAPTCHA_PATH,
        devId: String = deviceId,
        devFp: String = deviceFp
    ): Result<String> = runCatching {
        val url = "https://api-takumi-record.mihoyo.com/game_record/app/card/wapi/verifyVerification"
        val extra = HashMap<String, String>()
        extra["Content-Type"] = "application/json; charset=UTF-8"
        extra["x-rpc-challenge_path"] = challengePath
        extra["x-rpc-challenge_game"] = "hkrpg"
        val headers = recordHeaders("", geetestJson, cookies, devId, devFp, extra)
        val resp = http("POST", url, headers, geetestJson)
        android.util.Log.d("MysImport", "verifyVerification http=${resp.code} body=${resp.text.take(300)}")
        val root = runCatching { JSONObject(resp.text) }.getOrNull()
            ?: error("验证接口返回异常（HTTP ${resp.code}）")
        val code = root.optInt("retcode", -1)
        val msg = root.optString("message")
        if (code != 0) error(msg.ifBlank { "人机验证未通过（错误码 $code）" } + "（错误码 $code）")
        val token = root.optJSONObject("data")?.optString("challenge").orEmpty()
        if (token.isBlank()) error("验证响应缺少 challenge")
        token
    }

    /**
     * 战绩接口统一请求头：使用网页端（webstatic）客户端标识，与米游社网页版风控验证上下文一致。
     * avatar/info、createVerification、verifyVerification 与验证后重试都共用这套头，避免因上下文不一致导致验证失败（-1）。
     */
    private fun recordHeaders(
        query: String,
        body: String,
        cookies: Map<String, String>,
        devId: String,
        devFp: String,
        extra: Map<String, String> = emptyMap()
    ): Map<String, String> {
        val sortedQuery = query.split('&').filter { it.isNotBlank() }
            .sortedBy { it.substringBefore('=') }.joinToString("&")
        val h = LinkedHashMap<String, String>()
        h["User-Agent"] = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 miHoYoBBS/$RECORD_WEB_VERSION"
        h["Accept"] = "application/json, text/plain, */*"
        h["Accept-Language"] = "zh-CN,zh;q=0.9"
        h["Origin"] = "https://webstatic.mihoyo.com"
        h["Referer"] = "https://webstatic.mihoyo.com/"
        h["X-Requested-With"] = "com.mihoyo.hyperion"
        h["x-rpc-client_type"] = "5"
        h["x-rpc-app_version"] = RECORD_WEB_VERSION
        h["x-rpc-sys_version"] = "17.0.2"
        h["x-rpc-tool_verison"] = "v6.6.1-gr-cn"
        h["x-rpc-page"] = "v6.6.1-gr-cn_#/ys"
        h["x-rpc-device_name"] = "iPhone12,5"
        h["x-rpc-device_id"] = devId
        h["x-rpc-device_fp"] = devFp
        h["DS"] = dsX4(body, sortedQuery)
        h["Cookie"] = cookieHeader(cookies)
        h.putAll(extra)
        return h
    }

    /** 米游社战绩 property_type → 面板词条类型名 */
    private fun propertyTypeToAffix(t: Int): String? = when (t) {
        27 -> "HPDelta"
        29 -> "AttackDelta"
        31 -> "DefenceDelta"
        32 -> "HPAddedRatio"
        33 -> "AttackAddedRatio"
        34 -> "DefenceAddedRatio"
        51 -> "SpeedDelta"
        52 -> "CriticalChanceBase"
        53 -> "CriticalDamageBase"
        54 -> "SPRatioBase"
        55 -> "HealRatioBase"
        56 -> "StatusProbabilityBase"
        57 -> "StatusResistanceBase"
        58, 59 -> "BreakDamageAddedRatioBase"
        12 -> "PhysicalAddedRatio"
        14 -> "FireAddedRatio"
        16 -> "IceAddedRatio"
        18 -> "ThunderAddedRatio"
        20 -> "WindAddedRatio"
        22 -> "QuantumAddedRatio"
        24 -> "ImaginaryAddedRatio"
        else -> null
    }

    /** "6.9%" → 0.069；"705" → 705.0 */
    private fun parseStatValue(raw: String): Double {
        val s = raw.trim()
        return if (s.endsWith("%")) (s.dropLast(1).toDoubleOrNull() ?: 0.0) / 100.0
        else s.toDoubleOrNull() ?: 0.0
    }

    // ---------------- Enka 展柜 -> 角色 ----------------

    private fun normalizeAvatarId(raw: String): String {
        if (HsrData.characters.containsKey(raw)) return raw
        val n = raw.toIntOrNull()
        if (n != null && raw.length == 4 && raw.startsWith("80") && n % 2 == 0) {
            val cand = (n - 1).toString()
            if (HsrData.characters.containsKey(cand)) return cand
        }
        return raw
    }

    /** 拉取 Enka 公开展柜并转成角色列表（含星魂/行迹/技能/光锥/遗器） */
    fun fetchShowcase(uid: String): ImportOutcome {
        val raw = runCatching {
            http("GET", "https://enka.network/api/hsr/uid/$uid/", mapOf("User-Agent" to "EvernightHelper/1.0"))
        }.getOrElse { return ImportOutcome(false, "网络错误：${it.message}") }
        if (raw.code == 404) return ImportOutcome(false, "UID $uid 不存在或未公开角色展柜（404）")
        if (raw.code == 424) return ImportOutcome(false, "角色展柜更新中，请稍后再试（424）")
        if (raw.code != 200) return ImportOutcome(false, "展柜接口返回 ${raw.code}")
        val root = runCatching { JSONObject(raw.text) }.getOrNull() ?: return ImportOutcome(false, "展柜数据解析失败")
        val detail = root.optJSONObject("detailInfo") ?: return ImportOutcome(false, "展柜数据为空")
        val arr = detail.optJSONArray("avatarDetailList") ?: return ImportOutcome(false, "展柜里没有角色（请在游戏内设置角色展柜）")
        val out = ArrayList<RosterCharacter>()
        var skipped = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = normalizeAvatarId(o.optString("avatarId"))
            val ch = HsrData.character(id) ?: run { skipped++; continue }
            val level = o.optInt("level", 80).coerceIn(1, 80)
            val promotion = o.optInt("promotion", -1).let { if (it in 0..6) it else defaultPromotion(level) }
            val eidolon = o.optInt("rank", 0).coerceIn(0, 6)

            val traces = ArrayList<String>()
            var major = listOf(false, false, false)
            val skills = LinkedHashMap<String, Int>()
            o.optJSONArray("skillTreeList")?.let { ta ->
                for (j in 0 until ta.length()) {
                    val p = ta.optJSONObject(j) ?: continue
                    val pid = p.optString("pointId")
                    val lv = p.optInt("level", 0)
                    if (ch.statTraces.containsKey(pid)) {
                        if (lv > 0) traces += pid
                        continue
                    }
                    val suffix = pid.takeLast(3)
                    when (suffix) {
                        "001" -> skills["basic"] = lv
                        "002" -> skills["skill"] = lv
                        "003" -> skills["ult"] = lv
                        "004" -> skills["talent"] = lv
                        "101", "102", "103" -> {
                            val idx = suffix.last().digitToInt() - 1
                            val m = major.toMutableList(); if (idx in 0..2) { m[idx] = true; major = m }
                        }
                    }
                }
            }
            if (traces.isEmpty()) traces += ch.statTraces.keys

            // 光锥
            var lc: RosterLightcone? = null
            o.optJSONObject("equipment")?.let { e ->
                val tid = e.optString("tid")
                if (HsrData.lightcones.containsKey(tid)) {
                    val llv = e.optInt("level", 80).coerceIn(1, 80)
                    val lpr = e.optInt("promotion", -1).let { if (it in 0..6) it else defaultPromotion(llv) }
                    lc = RosterLightcone(tid, llv, lpr, e.optInt("rank", 1).coerceIn(1, 5))
                }
            }

            // 遗器
            val relics = LinkedHashMap<String, RosterRelic>()
            o.optJSONArray("relicList")?.let { ra ->
                for (j in 0 until ra.length()) {
                    val r = ra.optJSONObject(j) ?: continue
                    val tid = r.optString("tid")
                    val piece = HsrData.piece(tid) ?: continue
                    val subs = ArrayList<RosterSubAffix>()
                    r.optJSONArray("subAffixList")?.let { sa ->
                        for (k in 0 until sa.length()) {
                            val s = sa.optJSONObject(k) ?: continue
                            subs += RosterSubAffix(s.optString("affixId"), s.optInt("cnt", 1), s.optInt("step", 0))
                        }
                    }
                    relics[piece.slot] = RosterRelic(
                        pieceId = tid,
                        level = r.optInt("level", 0),
                        mainAffix = r.optInt("mainAffixId", 1).toString(),
                        subAffixes = subs
                    )
                }
            }

            out += RosterCharacter(
                id = id, level = level, promotion = promotion, eidolon = eidolon,
                lightcone = lc, relics = relics, traces = traces, majorTraces = major, skills = skills
            )
        }
        if (out.isEmpty()) return ImportOutcome(false, "展柜里的角色都不在本工具数据里（可能未收录新角色）", skipped = skipped)
        val nick = detail.optString("nickname")
        return ImportOutcome(true, "展柜读取成功：${nick.ifBlank { "玩家" }} 的 ${out.size} 名角色", out, skipped)
    }
}
