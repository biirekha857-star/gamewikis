package com.gameshelper.app.hsr

import org.json.JSONObject

/**
 * 角色扫描文件导入（容错解析）：支持类似 scanner-v4 的 JSON：
 * { version: 4, characters: [ { id/avatarId/name, level, ascension/promotion, eidolon/rank,
 *   traces: { stat_1: true ... } 或 [id...], skills: {basic,skill,ult,talent},
 *   lightcone: { id, level, ascension/promotion, superimpose/rank } } ], relics: [...] }
 * 只导入角色基础配置（等级/晋阶/星魂/行迹节点/技能等级/光锥），不处理遗器。
 */
object HsrImport {

    fun parseCharacters(text: String): List<RosterCharacter> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("characters") ?: return emptyList()
        val out = ArrayList<RosterCharacter>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rawId = o.optString("id").ifBlank { o.optString("avatarId") }.ifBlank { o.optString("avatar_id") }
            val ch = HsrData.characters[rawId]
                ?: HsrData.characterList.firstOrNull { it.name == o.optString("name") }
                ?: continue

            val level = o.optInt("level", 80).coerceIn(1, 80)
            val prOpt = o.optInt("ascension", o.optInt("promotion", -1))
            val promotion = if (prOpt in 0..6) prOpt else defaultPromotion(level)
            val eidolon = o.optInt("eidolon", o.optInt("rank", 0)).coerceIn(0, 6)

            // 行迹节点
            val traces = ArrayList<String>()
            val traceKeys = ch.statTraces.keys.sorted()
            o.optJSONArray("traces")?.let { ta ->
                for (j in 0 until ta.length()) {
                    val v = ta.optString(j)
                    if (v in ch.statTraces) traces += v
                }
            }
            o.optJSONObject("traces")?.let { to ->
                val ks = to.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    if (k.startsWith("stat_") && to.optBoolean(k, false)) {
                        val n = k.removePrefix("stat_").toIntOrNull() ?: continue
                        traceKeys.getOrNull(n - 1)?.let { if (it !in traces) traces += it }
                    }
                }
            }
            if (traces.isEmpty()) traces.addAll(traceKeys)

            // 技能等级
            val skills = LinkedHashMap<String, Int>()
            o.optJSONObject("skills")?.let { so ->
                for (k in listOf("basic", "skill", "ult", "talent")) {
                    val v = so.optInt(k, 0)
                    if (v > 0) skills[k] = v
                }
            }

            // 光锥
            var lc: RosterLightcone? = null
            o.optJSONObject("lightcone")?.let { lo ->
                val lid = lo.optString("id").ifBlank { lo.optString("item_id") }
                if (HsrData.lightcones.containsKey(lid)) {
                    val llv = lo.optInt("level", 80).coerceIn(1, 80)
                    val lpOpt = lo.optInt("ascension", lo.optInt("promotion", -1))
                    val lpr = if (lpOpt in 0..6) lpOpt else defaultPromotion(llv)
                    lc = RosterLightcone(
                        lid, llv, lpr,
                        lo.optInt("superimpose", lo.optInt("rank", 1)).coerceIn(1, 5)
                    )
                }
            }

            out += RosterCharacter(
                id = ch.id, level = level, promotion = promotion, eidolon = eidolon,
                lightcone = lc, traces = traces, skills = skills
            )
        }
        return out
    }
}
