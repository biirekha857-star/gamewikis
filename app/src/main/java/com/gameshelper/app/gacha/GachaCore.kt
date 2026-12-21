package com.gameshelper.app.gacha

import android.content.Context
import android.os.Build
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.regex.Pattern

/** 抽卡记录链接相关的纯逻辑：日志匹配、链接拼接、签名、数据模型。 */

object GachaCore {
    /** 解析粘贴的 Cookie：支持 "a=b; c=d"、JSON {"cookies":{...}} 或 {"ltuid_v2":..}。 */
    fun parseCookieText(text: String): Map<String, String> {
        val t = text.trim()
        if (t.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        if (t.startsWith("{")) {
            val o = runCatching { org.json.JSONObject(t) }.getOrNull() ?: return emptyMap()
            val src = o.optJSONObject("cookies") ?: o
            val ks = src.keys()
            while (ks.hasNext()) { val k = ks.next(); val v = src.optString(k); if (v.isNotBlank()) out[k] = v }
            return out
        }
        for (part in t.split(";", "\n")) {
            val p = part.trim().removePrefix("Cookie:").trim()
            val idx = p.indexOf('=')
            if (idx <= 0) continue
            val k = p.substring(0, idx).trim()
            val v = p.substring(idx + 1).trim().trim('"')
            if (k.isNotEmpty() && v.isNotEmpty()) out[k] = v
        }
        return out
    }

    /** 从 Cookie 里挑出账号 mid：兼容 App 登录态与 user.mihoyo.com 通行证登录态。 */
    fun pickMid(cookies: Map<String, String>): String = listOf(
        "mid", "stmid", "ltmid_v2", "ltmid", "account_mid_v2", "account_mid",
        "stuid", "stuid_v2", "login_uid", "ltuid_v2", "ltuid", "account_id_v2", "account_id"
    ).firstNotNullOfOrNull { k -> cookies[k]?.takeIf { it.isNotBlank() } } ?: ""

    /** 从 Cookie 里挑出 stoken（经典或 v2）。 */
    fun pickStoken(cookies: Map<String, String>): String = listOf("stoken", "stoken_v2")
        .firstNotNullOfOrNull { k -> cookies[k]?.takeIf { it.isNotBlank() } } ?: ""
}

object GachaLog {
    /** 原版 nx.java 日志匹配正则：只接受官方 gacha 域名 + authkey 的链接。 */
    const val PATTERN: String =
        "(https://(?:(?:webstatic(?:-sea)?|hk4e-api(?:-os)?|api(?:-os)?-takumi|gs|public-operation-(?:hk4e|hkrpg|nap))\\.(?:mihoyo|hoyoverse)\\.com\\S*gacha\\S*authkey\\S*|aki-gm-resources(?:-oversea)?\\.aki-game(?:\\.com|\\.net)\\S*gacha\\S*))"

    private val regex: Pattern = Pattern.compile(PATTERN)

    fun extract(line: String): String? {
        val m = regex.matcher(line)
        return if (m.find()) m.group(1) else null
    }

    fun extractLast(text: String): String? {
        var last: String? = null
        text.lineSequence().forEach { line -> extract(line)?.let { last = it } }
        return last
    }

    fun hintOf(url: String): String = when {
        url.contains("hk4e") || url.contains("hk4e-api") || url.contains("cn_gf01") -> "原神"
        url.contains("hkrpg") -> "崩铁"
        url.contains("nap") || url.contains("aki-game") -> "绝区零"
        else -> ""
    }
}

object GachaUrl {
    fun encodeAuthKey(authkey: String): String =
        authkey.replace("+", "%2B").replace("/", "%2F").replace("=", "%3D")

    /** 由 authkey 拼出抽卡记录页链接；非原神/绝区零国服返回 null。 */
    fun build(gameBiz: String, authkey: String): String? {
        val key = encodeAuthKey(authkey)
        return when (gameBiz) {
            "hk4e_cn" ->
                "https://public-operation-hk4e.mihoyo.com/gacha_info/api/getGachaLog" +
                    "?win_mode=fullscreen&no_joypad_close=1&authkey_ver=1&sign_type=2&auth_appid=webview_gacha" +
                    "&init_type=301&lang=zh-cn&device_type=mobile&plat_type=android&region=cn_gf01&authkey=$key" +
                    "&game_biz=hk4e_cn&gacha_type=301&page=1&size=5&end_id=0"
            "nap_cn" ->
                "https://public-operation-nap.mihoyo.com/common/gacha_record/api/getGachaLog" +
                    "?authkey_ver=1&sign_type=2&auth_appid=webview_gacha&win_mode=fullscreen&font_thickness_mode=1" +
                    "&init_log_gacha_type=2001&init_log_gacha_base_type=2&ui_layout=&button_mode=default" +
                    "&plat_type=android&is_gacha=1&no_joypad_close=1&authkey=$key&lang=zh-cn&region=prod_gf_cn" +
                    "&game_biz=nap_cn&page=1&size=5&gacha_type=2001&real_gacha_type=2&end_id="
            else -> null
        }
    }
}

/** 米游社 DS2 签名（client_type 5 = api-takumi 绑定接口，2 = 社区接口）。 */
object GachaDs {
    private val SALT_B64 = mapOf(
        5 to "5/X44Kn38azw8KKhpK328qakpq2i8vfx9q2go62n96z3paT28LLgqQ==",
        2 to "5/X44Kn2o/emrfGi8fCl8qCk8fGiofalpPKlpqyh8qSspaanprLgqQ==",
    )
    private const val CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private val rnd = java.security.SecureRandom()

    private fun salt(clientType: Int): ByteArray {
        val b64 = SALT_B64[clientType] ?: return ByteArray(0)
        val raw = android.util.Base64.decode(b64, 0)
        for (i in raw.indices) raw[i] = (raw[i].toInt() xor 148).toByte()
        return raw
    }

    fun sign(clientType: Int): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = buildString { repeat(6) { append(CHARS[rnd.nextInt(CHARS.length)]) } }
        val md = MessageDigest.getInstance("MD5")
        md.update(salt(clientType))
        md.update(t.toByteArray(Charsets.UTF_8))
        md.update("&r=".toByteArray(Charsets.UTF_8))
        md.update(r.toByteArray(Charsets.UTF_8))
        val hex = md.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it) }
        return "$t,$r,$hex"
    }

    fun urlEncode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

/** 账号 SDK 的 DS2 变体：md5("salt=" + salt + "&t=" + t + "&r=" + r + "&b=" + body + "&q=" + query)。 */
object GachaDsV2 {
    private const val SALT_PROD = "JwYDpKvLj6MrMqqYU6jTKF17KNO2PXoS"
    private const val CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890"
    val lifecycleId: String by lazy { UUID.randomUUID().toString() }

    fun sign(bodyJson: String = "{}", query: String = "", salt: String = SALT_PROD): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val rnd = java.security.SecureRandom()
        val r = buildString { repeat(6) { append(CHARS[rnd.nextInt(CHARS.length)]) } }
        val raw = "salt=$salt&t=$t&r=$r&b=$bodyJson&q=$query"
        val md = MessageDigest.getInstance("MD5")
        val hex = md.digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { String.format(Locale.ROOT, "%02x", it) }
        return "$t,$r,$hex"
    }
}

/** 一个游戏角色（原神/绝区零/崩铁）。 */
data class GachaRole(
    val gameBiz: String,
    val uid: String,
    val nickname: String,
    val gameType: String,
    val level: String,
    val region: String,
    val regionName: String,
) {
    val displayGame: String
        get() = when {
            gameBiz.startsWith("hk4e") -> "原神"
            gameBiz.startsWith("hkrpg") -> "崩铁"
            gameBiz.startsWith("nap") -> "绝区零"
            else -> "未知游戏"
        }
}

enum class LinkSource(val key: String, val label: String) {
    ADB("adb", "ADB 获取"),
    CLOUD("cloud", "云游戏获取"),
    ACCOUNT("account", "账号登录获取");

    companion object {
        fun of(key: String): LinkSource = entries.firstOrNull { it.key == key } ?: ACCOUNT
    }
}

/** 一次成功获取到的抽卡记录链接。 */
data class GachaLink(val url: String, val source: LinkSource, val gameHint: String = "", val time: Long = System.currentTimeMillis())

/** 抽卡记录链接页面/抓取共用的状态。 */
object GachaLinks {
    var result: GachaLink? = null
        private set

    fun publish(url: String, source: LinkSource, hint: String = GachaLog.hintOf(url)) {
        if (result?.url == url) return
        result = GachaLink(url, source, hint)
    }

    fun clear() { result = null }
}

/** 账号/app 级偏好（抽卡链接页面用到的少量状态），保存在 filesDir/gacha_prefs.json。 */
class GachaPrefs(ctx: Context) {
    private val file = File(ctx.applicationContext.filesDir, "gacha_prefs.json")
    var androidId: String = ""
    var deviceFp: String = ""
    var deviceFpVersion: Int = 0
    var seedId: String = ""
    var seedTime: Long = 0
    var adbExecMethod: Int = 0 // 0 Shizuku/Stellar，1 Root
    var adbCompat: Int = 0

    init { load() }

    @Synchronized
    fun load() {
        if (!file.exists()) return
        runCatching {
            val o = org.json.JSONObject(file.readText())
            androidId = o.optString("androidId", "")
            deviceFp = o.optString("deviceFp", "")
            deviceFpVersion = o.optInt("deviceFpVersion", 0)
            seedId = o.optString("seedId", "")
            seedTime = o.optLong("seedTime", 0L)
            adbExecMethod = o.optInt("adbExecMethod", 0)
            adbCompat = o.optInt("adbCompat", 0)
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val o = org.json.JSONObject()
            o.put("androidId", androidId); o.put("deviceFp", deviceFp)
            o.put("deviceFpVersion", deviceFpVersion); o.put("seedId", seedId)
            o.put("seedTime", seedTime); o.put("adbExecMethod", adbExecMethod); o.put("adbCompat", adbCompat)
            file.writeText(o.toString())
        }
    }

    fun deviceId(ctx: Context): String {
        if (androidId.isBlank()) {
            androidId = runCatching {
                android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
            }.getOrNull().orEmpty().ifBlank { UUID.randomUUID().toString() }
            save()
        }
        return androidId
    }

    fun storedFp(): String = deviceFp

    fun putFp(fp: String) {
        deviceFp = fp
        deviceFpVersion = if (fp.length >= 9) 1 else 0
        save()
    }
}
