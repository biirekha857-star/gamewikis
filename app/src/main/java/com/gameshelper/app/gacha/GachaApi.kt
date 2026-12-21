package com.gameshelper.app.gacha

import android.content.Context
import android.os.Build
import android.util.Base64
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher

/**
 * 米游社登录 / 游戏角色 / genAuthKey 接口（从 HoYoGet Next 的逻辑移植）。
 * 各请求的 header 集合逐字对齐原版，不要复用同一套「公共头」。
 */
class GachaApi(private val ctx: Context, private val prefs: GachaPrefs) {

    companion object {
        const val UA = "Mozilla/5.0 miHoYoBBS/2.111.0 HoYoGet/2.4.1"
        const val APP_VERSION = "2.111.0"
        const val APP_ID_BBS = "bll8iq97cem8"
        const val APP_ID_QR = "ddxf5dufpuyo"
        const val BBS_VERSION = "2.120.0"
        const val ACCOUNT_SDK_VERSION = "2.44.0"
        private const val RSA_PUBLIC_KEY =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDDvekdPMHN3AYhm/vktJT+YJr7cI5DcsNKqdsx5DZX0gDuWFuIjzdwButrIYPNmRJ1G8ybDIF7oDW2eEpm5sMbL9zs9ExXCdvqrn51qELbqj0XxtMTIpaCHFSI50PfPpTFV9Xt/hmyVwokoOXFlAEgCn+QCgGs52bFoYMtyi+xEQIDAQAB"
    }

    class HttpException(val code: Int, message: String) : Exception(message)

    data class LoginResult(val stoken: String, val mid: String, val nickname: String = "", val uidHint: String = "")
    data class QrTicket(val url: String, val ticket: String)
    enum class QrState { INIT, SCANNED, CONFIRMED, EXPIRED, ERROR }
    data class QrStatus(
        val state: QrState, val stoken: String = "", val mid: String = "",
        val message: String = "", val nickname: String = "", val uidHint: String = ""
    )
    data class ProfileInfo(val uid: String, val nickname: String, val avatar: String)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun exec(req: Request): JSONObject = try {
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && text.isBlank()) throw HttpException(resp.code, "HTTP ${resp.code}")
            JSONObject(text)
        }
    } catch (e: HttpException) {
        throw e
    } catch (e: Exception) {
        throw HttpException(-1, e.message ?: "网络错误")
    }

    private suspend fun getJson(url: String, headers: Map<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> b.header(k, v) }
        exec(b.build())
    }

    private suspend fun postJson(url: String, body: JSONObject, headers: Map<String, String>): JSONObject =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url).post(body.toString().toRequestBody(jsonMedia))
            headers.forEach { (k, v) -> b.header(k, v) }
            exec(b.build())
        }

    suspend fun deviceId(): String = prefs.deviceId(ctx)
    fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}"
    private fun deviceModel(): String = Build.MODEL ?: "Unknown"

    /**
     * 设备指纹注册：先注册再拿回 device_fp。直接用随机串会被风控判为异常客户端（例如 -464）。
     */
    suspend fun deviceFp(): String {
        val cached = prefs.deviceFp
        if (prefs.deviceFpVersion >= 1 && cached.length in 9..64) return cached
        val deviceId = deviceId()
        if (prefs.seedId.isBlank()) { prefs.seedId = UUID.randomUUID().toString(); prefs.save() }
        if (prefs.seedTime <= 0) { prefs.seedTime = System.currentTimeMillis(); prefs.save() }
        val bbsDeviceId = UUID.nameUUIDFromBytes("$deviceId${prefs.seedId}".toByteArray()).toString()
        val body = JSONObject()
            .put("app_name", "bbs_cn")
            .put("device_fp", "")
            .put("seed_id", prefs.seedId)
            .put("device_id", deviceId)
            .put("bbs_device_id", bbsDeviceId)
            .put("ext_fields", extFields())
            .put("platform", "2")
            .put("seed_time", prefs.seedTime.toString())
        val headers = mapOf(
            "User-Agent" to UA,
            "Content-Type" to "application/json",
            "x-rpc-app_version" to APP_VERSION,
            "x-rpc-client_type" to "2",
            "x-requested-with" to "com.mihoyo.hyperion",
        )
        val res = runCatching {
            postJson("https://public-data-api.mihoyo.com/device-fp/api/getFp", body, headers)
        }.getOrNull()
        val fp = res?.optJSONObject("data")?.optString("device_fp").orEmpty()
        val finalFp = fp.ifBlank { UUID.randomUUID().toString().replace("-", "") }
        prefs.putFp(finalFp)
        return finalFp
    }

    private fun extFields(): String {
        val dm = DisplayMetrics()
        runCatching {
            @Suppress("DEPRECATION")
            (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        }
        return JSONObject()
            .put("deviceName", Build.DEVICE)
            .put("model", Build.MODEL)
            .put("brand", Build.BRAND)
            .put("hardware", Build.HARDWARE)
            .put("deviceType", Build.TYPE)
            .put("productName", Build.PRODUCT)
            .put("board", Build.BOARD)
            .put("display", Build.DISPLAY)
            .put("screenSize", dm.widthPixels.toString() + "x" + dm.heightPixels)
            .put("isTablet", 0)
            .put("buildTime", Build.TIME.toString())
            .put("buildUser", Build.USER)
            .put("devId", "REL")
            .put("romCapacity", "unknown")
            .put("romRemain", "unknown")
            .put("ramRemain", "unknown")
            .put("aaid", "error_1008003")
            .put("proxyStatus", 0)
            .put("isRoot", 0)
            .toString()
    }

    private fun rsa(s: String): String {
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(RSA_PUBLIC_KEY, Base64.NO_WRAP)))
        val cipher = Cipher.getInstance("RSA/None/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return Base64.encodeToString(cipher.doFinal(s.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    /** 官方账号 SDK 的公共头（RequestUtils.getHeader）。 */
    private suspend fun porteHeaders(): MutableMap<String, String> {
        fun enc(s: String): String = GachaDs.urlEncode(s)
        return mutableMapOf(
            "x-rpc-app_id" to APP_ID_BBS,
            "x-rpc-client_type" to "2",
            "x-rpc-device_id" to enc(deviceId()),
            "x-rpc-device_fp" to enc(deviceFp()),
            "x-rpc-device_name" to enc(deviceName()),
            "x-rpc-device_model" to enc(deviceModel()),
            "x-rpc-sys_version" to enc(Build.VERSION.RELEASE ?: "15"),
            "x-rpc-game_biz" to "bbs_cn",
            "x-rpc-app_version" to BBS_VERSION,
            "x-rpc-sdk_version" to ACCOUNT_SDK_VERSION,
            "x-rpc-lifecycle_id" to GachaDsV2.lifecycleId,
            "x-rpc-account_version" to ACCOUNT_SDK_VERSION,
            "Accept" to "application/json",
            "Content-Type" to "application/json",
            "User-Agent" to UA,
        )
    }

    private suspend fun deviceHeaders(): MutableMap<String, String> = mutableMapOf(
        "User-Agent" to UA,
        "Accept" to "application/json",
        "x-rpc-device_id" to deviceId(),
        "x-rpc-device_fp" to deviceFp(),
        "x-rpc-device_name" to deviceName(),
        "x-rpc-device_model" to deviceModel(),
    )

    // ---------- 扫码 ----------

    suspend fun createQrLogin(): QrTicket {
        val headers = deviceHeaders().apply {
            put("Content-Type", "application/json")
            put("x-rpc-app_id", APP_ID_QR)
            put("x-rpc-client_type", "3")
        }
        val root = postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/createQRLogin",
            JSONObject(), headers
        )
        if (root.optInt("retcode") != 0) throw HttpException(root.optInt("retcode"), root.optString("message"))
        val data = root.getJSONObject("data")
        return QrTicket(data.getString("url"), data.optString("ticket"))
    }

    suspend fun queryQrStatus(ticket: String): QrStatus {
        val headers = deviceHeaders().apply {
            put("Content-Type", "application/json")
            put("x-rpc-app_id", APP_ID_QR)
            put("x-rpc-client_type", "3")
        }
        val root = postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/queryQRLoginStatus",
            JSONObject().put("ticket", ticket), headers
        )
        val code = root.optInt("retcode")
        if (code == -3501) return QrStatus(QrState.EXPIRED)
        if (code != 0) return QrStatus(QrState.ERROR, message = root.optString("message"))
        val data = root.getJSONObject("data")
        return when (val s = data.optString("status")) {
            "Init", "Created" -> QrStatus(QrState.INIT)
            "Scanned" -> QrStatus(QrState.SCANNED)
            "Confirmed" -> {
                val token = data.getJSONArray("tokens").getJSONObject(0).getString("token")
                val info = data.optJSONObject("user_info")
                val mid = info?.optString("mid").orEmpty()
                QrStatus(
                    QrState.CONFIRMED, token, mid,
                    nickname = firstNonBlank(info, "nickname", "name"),
                    uidHint = firstNonBlank(info, "uid", "account_id", "ltuid")
                )
            }
            else -> QrStatus(QrState.INIT, message = s)
        }
    }

    // ---------- 短信 / 密码 ----------

    suspend fun sendSmsCaptcha(mobile: String): String? {
        val body = JSONObject().put("mobile", rsa(mobile)).put("area_code", rsa("+86"))
        val headers = porteHeaders()
        headers["DS"] = GachaDsV2.sign(body.toString())
        headers["x-rpc-aigis"] = ""
        val root = postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-verifier/verifier/createLoginCaptcha",
            body, headers
        )
        val code = root.optInt("retcode")
        if (code == 0) return null
        if (code == -3101) return "需要人机验证，请改用扫码登录"
        return root.optString("message").ifBlank { "请求验证码失败" }
    }

    suspend fun loginBySms(mobile: String, captcha: String): LoginResult {
        val body = JSONObject()
            .put("area_code", rsa("+86"))
            .put("mobile", rsa(mobile))
            .put("action_type", "login_by_mobile_captcha")
            .put("captcha", captcha)
        val headers = porteHeaders()
        headers["DS"] = GachaDsV2.sign(body.toString())
        val root = postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/loginByMobileCaptcha",
            body, headers
        )
        if (root.optInt("retcode") != 0) throw HttpException(root.optInt("retcode"), root.optString("message"))
        val data = root.getJSONObject("data")
        val info = data.optJSONObject("user_info")
        return LoginResult(
            data.getJSONObject("token").getString("token"),
            info?.optString("mid").orEmpty(),
            nickname = firstNonBlank(info, "nickname", "name"),
            uidHint = firstNonBlank(info, "uid", "account_id", "ltuid"),
        )
    }

    /** 密码登录；需要人机验证时抛出提示。 */
    suspend fun loginByPassword(account: String, password: String): LoginResult {
        val body = JSONObject().put("account", rsa(account)).put("password", rsa(password))
        val headers = porteHeaders()
        headers["DS"] = GachaDsV2.sign(body.toString())
        headers["x-rpc-aigis"] = ""
        val root = postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/loginByPassword",
            body, headers
        )
        val code = root.optInt("retcode")
        when {
            code == 0 -> {
                val data = root.getJSONObject("data")
                return LoginResult(
                    data.getJSONObject("token").getString("token"),
                    data.getJSONObject("user_info").getString("mid")
                )
            }
            code == -3101 -> throw HttpException(code, "需要人机验证，请改用扫码登录")
            code == -3235 -> throw HttpException(code, "请在新设备登录验证后重试")
            else -> throw HttpException(code, root.optString("message").ifBlank { "账号密码登录失败" } + "($code)")
        }
    }

    // ---------- 账号信息 ----------

    suspend fun exchangeToken(stoken: String, mid: String, dstTokenType: Int): String {
        val body = JSONObject()
            .put("dst_token_type", dstTokenType)
            .put("mid", mid)
            .put("src_token", JSONObject().put("token", stoken).put("token_type", 1))
        val headers = porteHeaders()
        headers["DS"] = GachaDsV2.sign(body.toString())
        val root = postJson("https://passport-api.mihoyo.com/account/ma-cn-session/app/exchange", body, headers)
        if (root.optInt("retcode") != 0) throw HttpException(root.optInt("retcode"), root.optString("message"))
        return root.getJSONObject("data").getJSONObject("token").getString("token")
    }

    /** 用网页登录留下的 login_ticket 换取 stoken（user.mihoyo.com 通行证登录态兜底）。 */
    suspend fun exchangeLoginTicket(loginTicket: String, uid: String): String? = runCatching {
        val url = "https://api-takumi.mihoyo.com/auth/api/getMultiTokenByLoginTicket" +
            "?login_ticket=$loginTicket&token_types=3&uid=$uid"
        val headers = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
            "Referer" to "https://user.mihoyo.com/",
            "Origin" to "https://user.mihoyo.com"
        )
        val root = getJson(url, headers)
        if (root.optInt("retcode") != 0) return@runCatching null
        val list = root.optJSONObject("data")?.optJSONArray("list") ?: return@runCatching null
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            if (o.optString("name") == "stoken") {
                val t = o.optString("token")
                if (t.isNotBlank()) return@runCatching t
            }
        }
        null
    }.getOrNull()

    /** 用 ltoken_v2 读取当前用户资料（绕开 -464 的 getCookieAccountInfoBySToken）。 */
    suspend fun profileByLtoken(ltoken: String, mid: String): ProfileInfo? = runCatching {
        val headers = mutableMapOf(
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Origin" to "https://www.miyoushe.com",
            "Referer" to "https://www.miyoushe.com/",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36",
            "x-rpc-app_version" to "2.102.0",
            "x-rpc-client_type" to "4",
            "x-rpc-device_fp" to deviceFp(),
            "x-rpc-device_id" to deviceId(),
            "Cookie" to "ltoken_v2=$ltoken; ltmid_v2=$mid",
        )
        val root = getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2", headers)
        if (root.optInt("retcode") != 0) return@runCatching null
        val ui = root.optJSONObject("data")?.optJSONObject("user_info") ?: return@runCatching null
        val uid = ui.optString("uid")
        if (uid.isBlank()) return@runCatching null
        ProfileInfo(uid, ui.optString("nickname"), ui.optString("avatar_url"))
    }.getOrNull()

    // ---------- 游戏角色 + genAuthKey（原版 e91.c / e91.a） ----------

    /** 只保留 hk4e_cn / nap_cn（账号登录获取仅支持原神与绝区零）。 */
    suspend fun roles(stoken: String, mid: String): List<GachaRole> {
        val headers = mutableMapOf(
            "x-rpc-client_type" to "2",
            "x-rpc-verify_key" to "bll8iq97cem8",
            "User-Agent" to UA,
            "x-rpc-app_version" to APP_VERSION,
            "DS" to GachaDs.sign(2),
            "Cookie" to "stoken=$stoken;mid=$mid;",
        )
        val root = getJson("https://api-takumi.miyoushe.com/binding/api/getUserGameRolesByStoken", headers)
        if (root.optInt("retcode") != 0) throw HttpException(root.optInt("retcode"), root.optString("message"))
        val list = root.getJSONObject("data").getJSONArray("list")
        val out = mutableListOf<GachaRole>()
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            val biz = o.getString("game_biz")
            if (biz != "hk4e_cn" && biz != "nap_cn") continue
            out += GachaRole(
                gameBiz = biz,
                uid = o.getString("game_uid"),
                nickname = o.getString("nickname"),
                gameType = if (biz == "hk4e_cn") "原神" else "绝区零",
                level = o.optInt("level", 0).toString(),
                region = o.getString("region"),
                regionName = o.optString("region_name", ""),
            )
        }
        return out
    }

    suspend fun genAuthKey(mid: String, stoken: String, role: GachaRole): String {
        val body = JSONObject()
            .put("auth_appid", "webview_gacha")
            .put("game_biz", role.gameBiz)
            .put("game_uid", role.uid)
            .put("region", role.region)
        val headers = mutableMapOf(
            "User-Agent" to UA,
            "Cookie" to "mid=$mid; stoken=$stoken",
            "DS" to GachaDs.sign(5),
            "x-rpc-app_version" to APP_VERSION,
            "x-rpc-client_type" to "5",
        )
        val root = postJson("https://api-takumi.mihoyo.com/binding/api/genAuthKey", body, headers)
        if (root.optInt("retcode") != 0) throw HttpException(root.optInt("retcode"), root.optString("message"))
        return root.getJSONObject("data").getString("authkey")
    }

    /** 账号登录获取：genAuthKey -> 拼链接。 */
    suspend fun fetchLinkByAccount(mid: String, stoken: String, role: GachaRole): String? {
        val key = genAuthKey(mid, stoken, role)
        return GachaUrl.build(role.gameBiz, key)
    }

    private fun firstNonBlank(o: JSONObject?, vararg keys: String): String {
        if (o == null) return ""
        for (k in keys) {
            val v = o.optString(k)
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }
}
