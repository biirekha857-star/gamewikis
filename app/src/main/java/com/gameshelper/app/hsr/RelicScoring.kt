package com.gameshelper.app.hsr

/**
 * 遗器评分：把米游社配装推荐里的「副词条」推荐顺序解析成权重（1.0 / 0.8 / 0.6 ...），
 * 再按「有效词条数 = Σ 权重 × 词条出现次数」给遗器打分。
 */
object RelicScoring {
    private val tierWeights = listOf(1.0, 0.8, 0.6, 0.45, 0.3, 0.2, 0.1)

    /** 中文词条名 → 面板属性 key（HsrStats.NAMES 的 key） */
    private val aliases: Map<String, List<String>> = mapOf(
        "hp" to listOf("生命值", "生命"),
        "atk" to listOf("攻击力", "攻击"),
        "def" to listOf("防御力", "防御"),
        "spd" to listOf("速度"),
        "critRate" to listOf("暴击率", "暴击"),
        "critDmg" to listOf("暴击伤害", "爆伤", "暴伤"),
        "breakEffect" to listOf("击破特攻", "击破"),
        "ehr" to listOf("效果命中"),
        "effectRes" to listOf("效果抵抗"),
        "err" to listOf("能量恢复效率", "充能"),
        "healBoost" to listOf("治疗量加成", "治疗"),
        "dmgPhysical" to listOf("物理属性伤害提高", "物理伤害提高", "物理伤害", "物伤"),
        "dmgFire" to listOf("火属性伤害提高", "火伤害提高", "火伤害", "火伤"),
        "dmgIce" to listOf("冰属性伤害提高", "冰伤害提高", "冰伤害", "冰伤"),
        "dmgLightning" to listOf("雷属性伤害提高", "雷伤害提高", "雷伤害", "雷伤"),
        "dmgWind" to listOf("风属性伤害提高", "风伤害提高", "风伤害", "风伤"),
        "dmgQuantum" to listOf("量子属性伤害提高", "量子伤害提高", "量子伤害", "量子伤"),
        "dmgImaginary" to listOf("虚数属性伤害提高", "虚数伤害提高", "虚数伤害", "虚数伤")
    )

    /** 解析自由文本词条（如 "暴击率≥暴击伤害＝攻击力百分比＞速度"）成权重表。 */
    fun parseWeights(text: String): Map<String, Double> {
        if (text.isBlank()) return emptyMap()
        val norm = text
            .replace('≥', '>')
            .replace('＞', '>')
            .replace('＝', '|')
            .replace('=', '|')
            .replace('、', '|')
            .replace('，', '|')
            .replace(',', '|')
        val out = LinkedHashMap<String, Double>()
        norm.split('>').map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { idx, tier ->
            val w = tierWeights.getOrElse(idx) { 0.1 }
            for (tok in tier.split('|')) {
                val t = tok.trim()
                if (t.isEmpty() || t == "任意" || t == "无") continue
                for (k in resolveStat(t)) if (k !in out) out[k] = w
            }
        }
        return out
    }

    private fun resolveStat(token: String): List<String> {
        val t = token.trim()
        if (t.isEmpty()) return emptyList()
        if (t.contains("双暴")) return listOf("critRate", "critDmg")
        val out = ArrayList<String>()
        for ((key, names) in aliases) {
            if (names.any { t == it || t.contains(it) }) out += key
        }
        return out
    }

    /** 角色没有配装推荐时的通用权重（偏输出向）。 */
    fun defaultWeights(): Map<String, Double> = linkedMapOf(
        "critRate" to 1.0,
        "critDmg" to 0.9,
        "spd" to 0.8,
        "atk" to 0.7,
        "breakEffect" to 0.6,
        "ehr" to 0.5,
        "err" to 0.5,
        "hp" to 0.4,
        "def" to 0.4,
        "healBoost" to 0.4,
        "effectRes" to 0.3
    )

    /** 解析配装推荐里的主词条推荐：槽位 → 允许的属性 key 集合。 */
    fun mainRecommendations(stats: Map<String, String>): Map<String, Set<String>> {
        val slotOf = mapOf("躯干" to "BODY", "脚部" to "FOOT", "位面球" to "NECK", "连结绳" to "OBJECT")
        val out = HashMap<String, Set<String>>()
        for ((k, v) in stats) {
            val slot = slotOf[k] ?: continue
            if (v.isBlank() || v.contains("任意")) continue
            val keys = HashSet<String>()
            for (tok in v.split('、', '/', '或', '，', ',', '|')) {
                val t = tok.trim()
                if (t.isEmpty() || t == "任意" || t == "无") continue
                keys += resolveStat(t)
            }
            // 仅当解析结果都是真实属性 key（避免把 "攻击力百分比" 之类误判）时采用
            val valid = keys.filter { it in HsrStats.NAMES.keys }.toSet()
            if (valid.isNotEmpty()) out[slot] = valid
        }
        return out
    }

    data class SubLine(val label: String, val count: Int, val weight: Double)

    data class RelicScore(
        val effectiveRolls: Double,
        val totalRolls: Int,
        val grade: String,
        val advice: String,
        val mainMatch: Boolean?,
        val subs: List<SubLine>
    )

    fun score(
        rel: RosterRelic,
        weights: Map<String, Double>,
        mainRec: Map<String, Set<String>>
    ): RelicScore? {
        val piece = HsrData.piece(rel.pieceId) ?: return null
        val subGroup = HsrData.subAffixes[piece.subGroup] ?: return null
        val subs = ArrayList<SubLine>()
        var eff = 0.0
        var total = 0
        for (s in rel.subAffixes) {
            val def = subGroup[s.affix] ?: continue
            val stat = HsrStats.TYPES[def.type]?.stat ?: continue
            val w = weights[stat] ?: 0.0
            eff += w * s.count
            total += s.count
            subs += SubLine(HsrStats.typeLabel(def.type), s.count, w)
        }
        val mainType = HsrData.mainAffixes[piece.mainGroup]?.get(rel.mainAffix)?.type
        val mainStat = mainType?.let { HsrStats.TYPES[it]?.stat }
        val rec = mainRec[piece.slot]
        val mainMatch: Boolean? = if (rec != null && mainStat != null) mainStat in rec else null

        val grade = when {
            eff >= 5.0 -> "S"
            eff >= 3.5 -> "A"
            eff >= 2.0 -> "B"
            eff >= 1.0 -> "C"
            else -> "D"
        }
        val advice = when (grade) {
            "S" -> "值得强化 · 建议锁定"
            "A" -> "值得强化"
            "B" -> "过渡可用"
            "C" -> "词条一般"
            else -> "可作狗粮"
        }
        return RelicScore(eff, total, grade, advice, mainMatch, subs)
    }
}
