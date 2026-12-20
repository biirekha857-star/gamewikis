package com.gameshelper.app.gacha

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 抽卡记录链接解析与分页拉取。
 *
 * 关键：抓到的「链接」可能是抽卡历史网页地址，也可能是 API 地址（不同设备/方式抓到的形态不同）。
 * 这里统一从链接里取出 authkey，再用官方 API 端点 + 标准参数重新构造请求，
 * 这样不管抓到的是页面还是接口都能正常分析。
 */
object GachaFetch {

    /** 抽卡链接所属游戏（由域名的 game_biz / 路径判断）。 */
    fun gameOf(url: String): GachaGame? {
        val u = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val biz = u.getQueryParameter("game_biz").orEmpty()
        val host = u.host.orEmpty().lowercase()
        val path = u.path.orEmpty().lowercase()
        return when {
            biz == "hk4e_cn" || host.contains("hk4e") || path.contains("hk4e") -> GachaGame.YS
            biz == "nap_cn" || host.contains("nap") || host.contains("aki-game") || path.contains("nap") || path.contains("zzz") -> GachaGame.ZZZ
            biz == "hkrpg_cn" || host.contains("hkrpg") || path.contains("hkrpg") || path.contains("sr/") -> GachaGame.GSR
            else -> null
        }
    }

    /** 从原始链接取出 queryString，并去掉分页/池子参数（保留 authkey / sign_type / game_biz 等原样）。 */
    private fun baseQuery(url: String): String {
        // 去掉 #fragment：抓到的链接常带 #/gacha 之类的 hash 路由，
        // 不裁掉的话后面追加的 &gacha_type=... 会落进 fragment，服务端收不到分页参数 → 返回空列表。
        val noHash = url.substringBefore("#")
        val raw = noHash.substringAfter("?", "")
        val drop = setOf("page", "size", "gacha_type", "real_gacha_type", "end_id", "init_gacha_type", "init_log_gacha_type", "init_log_gacha_base_type", "init_type")
        return raw.split("&").filter { it.isNotBlank() && it.substringBefore("=") !in drop }.joinToString("&")
    }

    private fun hostOf(url: String, game: GachaGame): String {
        val host = runCatching { Uri.parse(url) }.getOrNull()?.host?.lowercase().orEmpty()
        val intl = (host.contains("hoyoverse.com") || host.contains("webstatic-sea") || host.contains("api-os-takumi"))
        return when (game) {
            GachaGame.YS -> if (intl) "https://public-operation-hk4e-sg.hoyoverse.com" else "https://public-operation-hk4e.mihoyo.com"
            GachaGame.ZZZ -> if (intl) "https://public-operation-nap-sg.hoyoverse.com" else "https://public-operation-nap.mihoyo.com"
            GachaGame.GSR -> if (intl) "https://public-operation-hkrpg-sg.hoyoverse.com" else "https://public-operation-hkrpg.mihoyo.com"
        }
    }

    private fun apiPathOf(game: GachaGame, gachaType: String): String = when (game) {
        GachaGame.YS -> "/gacha_info/api/getGachaLog"
        GachaGame.ZZZ -> "/common/gacha_record/api/getGachaLog"
        GachaGame.GSR -> if (gachaType in setOf("21", "22")) "/common/hkrpg_gacha_record/api/getLdGachaLog" else "/common/hkrpg_gacha_record/api/getGachaLog"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** 拉取全部抽卡记录。 */
    suspend fun fetchAll(url: String, onProgress: (Int) -> Unit = {}): List<GachaRecord> = withContext(Dispatchers.IO) {
        val game = gameOf(url) ?: throw IllegalArgumentException("无法识别的抽卡链接（请确认链接来自对应游戏）")
        if (!url.contains("authkey=")) throw IllegalArgumentException("链接里缺少 authkey")
        val baseQuery = baseQuery(url)
        val host = hostOf(url, game)

        val types = gachaTypes(game)
        val out = LinkedHashMap<String, GachaRecord>() // id -> record，去重
        var lastError: String? = null
        var anyOk = false
        for (type in types) {
            var endId = "0"
            var page = 1
            while (true) {
                val u = "$host${apiPathOf(game, type)}?$baseQuery&gacha_type=$type&page=$page&size=20&end_id=$endId"
                var json = getJson(u)
                // 频率限制（retcode -110 visit too frequently）：等一会儿重试一次
                if (json.optInt("retcode", 0) == -110) {
                    kotlinx.coroutines.delay(1200)
                    json = getJson(u)
                }
                val rc = json.optInt("retcode", 0)
                val data = json.optJSONObject("data")
                val list = data?.optJSONArray("list") ?: json.optJSONArray("list")
                if (rc != 0) {
                    lastError = json.optString("message").ifBlank { "接口返回 $rc" }
                    break // 该池子失败（比如未开放/无记录），继续其它池子
                }
                anyOk = true
                if (list == null) break
                if (list.length() == 0) break
                for (i in 0 until list.length()) {
                    val o = list.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isNotBlank()) out[id] = GachaRecord(
                        id = id,
                        game = game, uid = o.optString("uid"), gachaType = type,
                        itemId = o.optString("item_id"),
                        // 接口返回的字段是 name（旧文档里也见过 item_name，做兼容）
                        itemName = o.optString("name").ifBlank { o.optString("item_name") },
                        itemType = o.optString("item_type"),
                        time = o.optString("time"),
                        rankType = o.optInt("rank_type"), count = o.optString("count")
                    )
                }
                onProgress(out.size)
                // 分页：接口不一定给 has_more/end_id（星铁就没有），
                // 按「本页条数 > 0 就继续下一页」翻页，end_id 取本页最后一条的 id。
                val lastId = list.optJSONObject(list.length() - 1)?.optString("id").orEmpty()
                if (list.length() == 0) break
                page++
                if (lastId.isNotBlank()) endId = lastId
                kotlinx.coroutines.delay(300) // 防止触发频率限制
                if (page > 500) break
            }
            kotlinx.coroutines.delay(200)
        }
        if (!anyOk && lastError != null) throw IllegalStateException(lastError)
        out.values.sortedByDescending { it.time }
    }

    private fun gachaTypes(game: GachaGame): List<String> = when (game) {
        GachaGame.YS -> listOf("301", "400", "302", "500")          // 角色 / 武器 / 常驻 / 千星奇域·装扮
        GachaGame.ZZZ -> listOf("2001", "3001", "1001")              // 独家频段 / 音擎频段 / 常驻频段
        GachaGame.GSR -> listOf("11", "12", "21", "22", "1", "2")   // 角色活动 / 光锥活动 / 联动角色 / 联动光锥 / 常驻 / 新手
    }

    private fun getJson(url: String): JSONObject {
        val req = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0 Mobile Safari/537.36")
            .header("Accept", "application/json, text/plain, */*")
            .get().build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            runCatching { JSONObject(text) }.getOrElse {
                android.util.Log.w("GachaFetch", "non-JSON HTTP ${resp.code} url=${url.take(200)} body=${text.take(300)}")
                throw IllegalStateException("响应解析失败（HTTP ${resp.code}）：${text.replace(Regex("\\s+"), " ").take(160)}")
            }.let { return it }
        }
    }
}

enum class GachaGame(val label: String, val biz: String) {
    YS("原神", "hk4e_cn"),
    ZZZ("绝区零", "nap_cn"),
    GSR("崩坏：星穹铁道", "hkrpg_cn")
}

data class GachaRecord(
    val game: GachaGame,
    val uid: String,
    val gachaType: String,
    val itemId: String,
    val itemName: String,
    val time: String,
    val rankType: Int,
    val count: String,
    val itemType: String = "",
    val id: String = "",
) {
    /** rank_type：5=五星，4=四星，3=三星 */
    val isFiveStar: Boolean get() = rankType == 5
    val isFourStar: Boolean get() = rankType == 4
}
