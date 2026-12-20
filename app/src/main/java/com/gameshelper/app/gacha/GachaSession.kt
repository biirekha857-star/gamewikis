package com.gameshelper.app.gacha

import android.content.Context
import org.json.JSONObject
import java.io.File

/** 账号登录态（抽卡链接获取用）：一个 mid 一条 stoken。保存在 filesDir/gacha_session.json。 */
data class GachaAccount(
    val mid: String,
    val nickname: String = "",
    val stoken: String = "",
    val mysUid: String = "",
    val avatar: String = "",
    val loginTime: Long = 0L,
)

class GachaSession(ctx: Context) {
    private val file = File(ctx.applicationContext.filesDir, "gacha_session.json")
    var accounts: List<GachaAccount> = emptyList()
    var currentMid: String = ""

    init { load() }

    val current: GachaAccount? get() = accounts.firstOrNull { it.mid == currentMid } ?: accounts.firstOrNull()
    val loggedIn: Boolean get() = current?.stoken?.isNotBlank() == true

    @Synchronized
    fun load() {
        if (!file.exists()) return
        runCatching {
            val o = JSONObject(file.readText())
            currentMid = o.optString("currentMid", "")
            val arr = o.optJSONArray("accounts") ?: return
            val out = ArrayList<GachaAccount>()
            for (i in 0 until arr.length()) {
                val a = arr.optJSONObject(i) ?: continue
                out += GachaAccount(
                    mid = a.optString("mid"), nickname = a.optString("nickname"),
                    stoken = a.optString("stoken"), mysUid = a.optString("mysUid"),
                    avatar = a.optString("avatar"), loginTime = a.optLong("loginTime", 0)
                )
            }
            accounts = out
            if (currentMid.isBlank()) currentMid = accounts.firstOrNull()?.mid ?: ""
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val o = JSONObject()
            o.put("currentMid", currentMid)
            val arr = org.json.JSONArray()
            for (a in accounts) {
                arr.put(JSONObject().apply {
                    put("mid", a.mid); put("nickname", a.nickname); put("stoken", a.stoken)
                    put("mysUid", a.mysUid); put("avatar", a.avatar); put("loginTime", a.loginTime)
                })
            }
            o.put("accounts", arr)
            file.writeText(o.toString())
        }
    }

    @Synchronized
    fun upsert(account: GachaAccount) {
        accounts = accounts.filter { it.mid != account.mid } + account
        currentMid = account.mid
        save()
    }

    @Synchronized
    fun remove(mid: String) {
        accounts = accounts.filter { it.mid != mid }
        if (currentMid == mid) currentMid = accounts.firstOrNull()?.mid ?: ""
        save()
    }
}
