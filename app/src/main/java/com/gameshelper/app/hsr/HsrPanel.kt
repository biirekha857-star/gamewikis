package com.gameshelper.app.hsr

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

// ---------------- 角色仓库数据模型 ----------------

data class RosterSubAffix(val affix: String, val count: Int, val step: Int)

data class RosterRelic(
    val pieceId: String,
    val level: Int = 0,
    val mainAffix: String = "1",
    val subAffixes: List<RosterSubAffix> = emptyList()
)

data class RosterLightcone(
    val id: String,
    val level: Int = 80,
    val promotion: Int = 6,
    val superimpose: Int = 1
)

/** 一套保存的配装方案（等级/晋阶/星魂/光锥/遗器/行迹/技能等级） */
data class RosterBuild(
    val id: String,
    val name: String,
    val level: Int,
    val promotion: Int,
    val eidolon: Int,
    val lightcone: RosterLightcone?,
    val relics: Map<String, RosterRelic>,
    val traces: List<String>,
    val majorTraces: List<Boolean>,
    val skills: Map<String, Int>
)

data class RosterCharacter(
    val id: String,
    val level: Int = 80,
    val promotion: Int = 6,
    val eidolon: Int = 0,
    val lightcone: RosterLightcone? = null,
    /** 槽位 -> 遗器：HEAD / HAND / BODY / FOOT / NECK / OBJECT */
    val relics: Map<String, RosterRelic> = emptyMap(),
    /** 已点亮的行迹节点（statTraces 的 key） */
    val traces: List<String> = emptyList(),
    /** 大行迹（3 个额外能力）开关 */
    val majorTraces: List<Boolean> = listOf(true, true, true),
    /** 技能等级 */
    val skills: Map<String, Int> = emptyMap(),
    /** 保存的配装方案 */
    val builds: List<RosterBuild> = emptyList(),
    /** 自定义数值（原版 Lv.999 自定义数值）：属性 key -> 覆盖后的总值（百分比仍为小数） */
    val customStats: Map<String, Double> = emptyMap()
) {
    fun toBuild(id: String, name: String) =
        RosterBuild(id, name, level, promotion, eidolon, lightcone, relics, traces, majorTraces, skills)

    fun applyBuild(b: RosterBuild) = copy(
        level = b.level, promotion = b.promotion, eidolon = b.eidolon, lightcone = b.lightcone,
        relics = b.relics, traces = b.traces, majorTraces = b.majorTraces, skills = b.skills
    )
}

// ---------------- 属性定义 ----------------

object HsrStats {
    val ORDER = listOf(
        "hp", "atk", "def", "spd", "critRate", "critDmg", "breakEffect", "elation",
        "healBoost", "err", "ehr", "effectRes",
        "dmgPhysical", "dmgFire", "dmgIce", "dmgLightning", "dmgWind", "dmgQuantum", "dmgImaginary", "dmgAll", "healTaken"
    )

    /** 生命/攻击/防御/速度 展示时取整 */
    val FLOORED = setOf("hp", "atk", "def", "spd")

    val NAMES = mapOf(
        "hp" to "生命值", "atk" to "攻击力", "def" to "防御力", "spd" to "速度",
        "critRate" to "暴击率", "critDmg" to "暴击伤害", "breakEffect" to "击破特攻",
        "elation" to "欢愉度", "healBoost" to "治疗量加成", "err" to "能量恢复效率",
        "ehr" to "效果命中", "effectRes" to "效果抵抗",
        "dmgPhysical" to "物理属性伤害提高", "dmgFire" to "火属性伤害提高", "dmgIce" to "冰属性伤害提高",
        "dmgLightning" to "雷属性伤害提高", "dmgWind" to "风属性伤害提高", "dmgQuantum" to "量子属性伤害提高",
        "dmgImaginary" to "虚数属性伤害提高", "dmgAll" to "全属性伤害提高", "healTaken" to "受治疗加成"
    )

    /** 面板上默认展示的核心属性 */
    val CORE = listOf("hp", "atk", "def", "spd", "critRate", "critDmg", "breakEffect", "ehr", "effectRes", "err", "healBoost")

    val SLOT_NAMES = mapOf(
        "HEAD" to "头部", "HAND" to "手部", "BODY" to "躯干", "FOOT" to "脚部", "NECK" to "位面球", "OBJECT" to "连结绳"
    )
    val SLOT_ORDER = listOf("HEAD", "HAND", "BODY", "FOOT", "NECK", "OBJECT")

    enum class Kind { FLAT, PCT, BASE, ADD }

    data class TypeInfo(val stat: String, val kind: Kind)

    /** 原版 a7 属性类型映射表（逐项照搬） */
    val TYPES: Map<String, TypeInfo> = buildMap {
        put("HPDelta", TypeInfo("hp", Kind.FLAT))
        put("HPAddedRatio", TypeInfo("hp", Kind.PCT))
        put("AttackDelta", TypeInfo("atk", Kind.FLAT))
        put("AttackAddedRatio", TypeInfo("atk", Kind.PCT))
        put("DefenceDelta", TypeInfo("def", Kind.FLAT))
        put("DefenceAddedRatio", TypeInfo("def", Kind.PCT))
        put("SpeedDelta", TypeInfo("spd", Kind.FLAT))
        put("SpeedAddedRatio", TypeInfo("spd", Kind.PCT))
        put("BaseSpeed", TypeInfo("spd", Kind.BASE))
        put("CriticalChance", TypeInfo("critRate", Kind.ADD))
        put("CriticalChanceBase", TypeInfo("critRate", Kind.ADD))
        put("CriticalDamage", TypeInfo("critDmg", Kind.ADD))
        put("CriticalDamageBase", TypeInfo("critDmg", Kind.ADD))
        put("BreakDamageAddedRatio", TypeInfo("breakEffect", Kind.ADD))
        put("BreakDamageAddedRatioBase", TypeInfo("breakEffect", Kind.ADD))
        put("HealRatio", TypeInfo("healBoost", Kind.ADD))
        put("HealRatioBase", TypeInfo("healBoost", Kind.ADD))
        put("SPRatio", TypeInfo("err", Kind.ADD))
        put("SPRatioBase", TypeInfo("err", Kind.ADD))
        put("StatusProbability", TypeInfo("ehr", Kind.ADD))
        put("StatusProbabilityBase", TypeInfo("ehr", Kind.ADD))
        put("StatusResistance", TypeInfo("effectRes", Kind.ADD))
        put("StatusResistanceBase", TypeInfo("effectRes", Kind.ADD))
        put("ElationDamageAddedRatio", TypeInfo("elation", Kind.ADD))
        put("ElationDamageAddedRatioBase", TypeInfo("elation", Kind.ADD))
        put("PhysicalAddedRatio", TypeInfo("dmgPhysical", Kind.ADD))
        put("FireAddedRatio", TypeInfo("dmgFire", Kind.ADD))
        put("IceAddedRatio", TypeInfo("dmgIce", Kind.ADD))
        put("ThunderAddedRatio", TypeInfo("dmgLightning", Kind.ADD))
        put("WindAddedRatio", TypeInfo("dmgWind", Kind.ADD))
        put("QuantumAddedRatio", TypeInfo("dmgQuantum", Kind.ADD))
        put("ImaginaryAddedRatio", TypeInfo("dmgImaginary", Kind.ADD))
        put("AllDamageTypeAddedRatio", TypeInfo("dmgAll", Kind.ADD))
        put("HealTakenRatio", TypeInfo("healTaken", Kind.ADD))
    }

    /** 词条类型显示名（原版 aE）：百分比生命/攻击/防御带 %，其余按属性名 */
    fun typeLabel(type: String): String {
        val info = TYPES[type] ?: return type
        val name = NAMES[info.stat] ?: info.stat
        return if (info.kind == Kind.PCT && (info.stat == "hp" || info.stat == "atk" || info.stat == "def")) "$name%" else name
    }

    /** 词条数值显示（原版 aF/aw） */
    fun formatAffixValue(type: String, value: Double): String {
        val info = TYPES[type] ?: return value.toString()
        return when (info.kind) {
            Kind.FLAT, Kind.BASE ->
                if (info.stat == "spd") {
                    val v = Math.floor(value * 10 + 0.000001) / 10.0
                    if (v == Math.floor(v)) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
                } else Math.floor(value + 1e-9).toLong().toString()
            else -> String.format(Locale.US, "%.1f%%", Math.floor(value * 1000 + 0.000001) / 10.0)
        }
    }
}

data class StatSource(val label: String, val from: String, val value: Double)

class StatEntry {
    var base: Double = 0.0
    var bonus: Double = 0.0
    var total: Double = 0.0
    val sources = ArrayList<StatSource>()
}

class PanelResult {
    val stats: Map<String, StatEntry> = HsrStats.ORDER.associateWith { StatEntry() }

    operator fun get(stat: String): StatEntry = stats.getValue(stat)

    fun total(stat: String): Double = stats[stat]?.total ?: 0.0

    /** 原版 aw：整数属性取整；百分比显示成 1 位小数（如 5.0%）。速度用 showSpeed。 */
    fun format(stat: String, value: Double): String {
        if (stat == "spd") return formatSpeed(value)
        return if (stat in HsrStats.FLOORED) {
            Math.floor(value + 1e-9).toLong().toString()
        } else {
            String.format(Locale.US, "%.1f%%", Math.floor(value * 1000 + 0.000001) / 10.0)
        }
    }

    fun formatSpeed(value: Double): String {
        val v = Math.floor(value * 10 + 0.000001) / 10.0
        return if (v == Math.floor(v)) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
    }

    fun display(stat: String): String = format(stat, total(stat))

    /** 绿色加成差值（原版 az） */
    fun delta(stat: String): String {
        val e = stats[stat] ?: return ""
        return if (stat == "spd") {
            val d = (Math.floor(e.total * 10 + 0.000001) - Math.floor(e.base * 10 + 0.000001)) / 10.0
            if (d == 0.0) "" else "+" + (if (d == Math.floor(d)) d.toLong().toString() else String.format(Locale.US, "%.1f", d))
        } else if (stat in HsrStats.FLOORED) {
            val d = Math.floor(e.total + 1e-9).toLong() - Math.floor(e.base + 1e-9).toLong()
            if (d == 0L) "" else "+$d"
        } else {
            val d = Math.floor(e.total * 1000 + 0.000001) / 10.0 - Math.floor(e.base * 1000 + 0.000001) / 10.0
            if (Math.abs(d) < 0.05) "" else String.format(Locale.US, "+%.1f%%", d)
        }
    }
}

/** 等级 -> 可能突破阶（原版 aB） */
fun promotionsAtLevel(level: Int): List<Int> {
    val p = max(0, min(6, Math.ceil((level - 20) / 10.0).toInt()))
    val threshold = 20 + 10 * p
    return if (p < 6 && level == threshold) listOf(p, p + 1) else listOf(p)
}

/** 默认晋阶：按等级取最高可用晋阶（原版 ag） */
fun defaultPromotion(level: Int): Int = promotionsAtLevel(level).lastOrNull() ?: 0

/** 原版 av：1:1 复刻的面板计算 */
object HsrPanel {

    private class LabeledProp(val prop: StatProp, val label: String, val from: String)

    fun compute(rc: RosterCharacter, view: String? = null): PanelResult {
        val ch = HsrData.character(rc.id) ?: error("角色 ${rc.id} 不在数据里，可能是新角色")
        val promo = ch.promotions.getOrNull(rc.promotion) ?: ch.promotions.lastOrNull() ?: error("缺少${ch.name}的属性数据")
        val res = PanelResult()
        val lv = rc.level.toDouble()
        res["hp"].base = promo.hp[0] + promo.hp[1] * (lv - 1)
        res["atk"].base = promo.atk[0] + promo.atk[1] * (lv - 1)
        res["def"].base = promo.def[0] + promo.def[1] * (lv - 1)
        res["spd"].base = promo.spd
        res["critRate"].base = promo.critRate
        res["critDmg"].base = promo.critDmg
        res["err"].base = 1.0

        val props = ArrayList<LabeledProp>()

        // ---- 光锥 ----
        rc.lightcone?.let { lcRef ->
            // 数据未收录的光锥/突破阶跳过，不让整块面板计算失败
            val lc = HsrData.lightcone(lcRef.id) ?: return@let
            val lp = lc.promotions.getOrNull(lcRef.promotion) ?: lc.promotions.lastOrNull() ?: return@let
            val llv = lcRef.level.toDouble()
            res["hp"].base += lp.hp[0] + lp.hp[1] * (llv - 1)
            res["atk"].base += lp.atk[0] + lp.atk[1] * (llv - 1)
            res["def"].base += lp.def[0] + lp.def[1] * (llv - 1)
            if (lc.path == ch.path) {
                lc.panelProps.getOrNull(lcRef.superimpose - 1)?.forEach {
                    props += LabeledProp(it, "光锥·${lc.name}", "cone")
                }
                if (view != "card") {
                    // 原版 aq：仅 23058 有随角色能量上限变化的属性
                    if (lc.id == "23058") {
                        val p = lc.skillParams.getOrNull(lcRef.superimpose - 1)
                        if (p != null && p.size >= 7) {
                            props += LabeledProp(StatProp("SPRatioBase", p[3]), "光锥·${lc.name}", "cone")
                            val em = HsrData.energyMax[rc.id] ?: 0
                            val n = Math.floor(min(p[6], max(0.0, em - p[4])) / 10.0)
                            if (n > 0) {
                                props += LabeledProp(
                                    StatProp("SPRatioBase", n * p[5]),
                                    "光锥·${lc.name}（能量上限）", "cone"
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- 行迹（属性节点） ----
        for (tid in rc.traces) {
            ch.statTraces[tid]?.forEach { props += LabeledProp(it, "行迹", "trace") }
        }

        // ---- 遗器主副词条 ----
        for (rel in rc.relics.values) {
            val piece = HsrData.piece(rel.pieceId) ?: continue
            val setName = HsrData.relicSet(piece.setId)?.name ?: "套装 ${piece.setId}"
            val slotName = HsrStats.SLOT_NAMES[piece.slot] ?: piece.slot
            val mainDef = HsrData.mainAffixes[piece.mainGroup]?.get(rel.mainAffix)
            if (mainDef != null) {
                props += LabeledProp(
                    StatProp(mainDef.type, mainDef.base + mainDef.step * rel.level),
                    "$setName·$slotName（主词条）", "relic"
                )
            }
            for (sub in rel.subAffixes) {
                val def = HsrData.subAffixes[piece.subGroup]?.get(sub.affix) ?: continue
                props += LabeledProp(
                    StatProp(def.type, def.base * sub.count + def.step * sub.step),
                    "$setName·$slotName", "relic"
                )
            }
        }

        // ---- 套装效果 ----
        val setCounts = LinkedHashMap<String, Int>()
        for (rel in rc.relics.values) {
            val setId = HsrData.piece(rel.pieceId)?.setId ?: continue
            if (setId.isNotEmpty()) setCounts[setId] = (setCounts[setId] ?: 0) + 1
        }
        for ((setId, count) in setCounts) {
            val set = HsrData.relicSet(setId) ?: continue
            if (count >= 2) set.properties.getOrNull(0)?.forEach { props += LabeledProp(it, "${set.name}·2 件", "set") }
            if (count >= 4) set.properties.getOrNull(1)?.forEach { props += LabeledProp(it, "${set.name}·4 件", "set") }
        }

        // ---- 第一遍：基础值类（BaseSpeed 等） ----
        for (lp in props) {
            val info = HsrStats.TYPES[lp.prop.type] ?: continue
            if (info.kind == HsrStats.Kind.BASE) {
                val e = res[info.stat]
                e.base += lp.prop.value
                e.sources += StatSource(lp.label + "（白值）", lp.from, lp.prop.value)
            }
        }
        // ---- 第二遍：百分比/固定值 ----
        for (lp in props) {
            val info = HsrStats.TYPES[lp.prop.type] ?: continue
            if (info.kind == HsrStats.Kind.BASE) continue
            val e = res[info.stat]
            val delta = if (info.kind == HsrStats.Kind.PCT) e.base * lp.prop.value else lp.prop.value
            e.bonus += delta
            e.sources += StatSource(lp.label, lp.from, delta)
        }
        for (s in HsrStats.ORDER) {
            val e = res[s]
            e.total = e.base + e.bonus
        }
        return res
    }

    /** 原版 Lv.999 自定义数值：把指定属性总值覆盖为用户填写值 */
    fun applyCustom(panel: PanelResult, custom: Map<String, Double>) {
        for ((stat, value) in custom) {
            val e = panel.stats[stat] ?: continue
            e.total = value
            e.bonus = value - e.base
        }
    }

    /** 校验遗器主副词条（原版 af 1:1）：返回 null 表示合法，否则为错误文案 */
    fun validateRelic(rel: RosterRelic): String? {
        val piece = HsrData.piece(rel.pieceId) ?: return "这件遗器暂未收录（${rel.pieceId}）"
        val maxLv = piece.rarity * 3
        if (rel.level < 0 || rel.level > maxLv) return "强化等级 +${rel.level} 超过上限：${piece.rarity} 星遗器最高 +$maxLv"
        val main = HsrData.mainAffixes[piece.mainGroup]?.get(rel.mainAffix) ?: return "没有选择有效的主词条"
        val subs = rel.subAffixes
        if (subs.size > 4) return "副词条最多 4 条，当前填了 ${subs.size} 条"
        val types = ArrayList<String>()
        for (s in subs) {
            val d = HsrData.subAffixes[piece.subGroup]?.get(s.affix)?.type ?: return "存在无法识别的副词条"
            types += d
        }
        if (types.toSet().size != types.size) return "副词条属性重复了，每条属性只能出现一次"
        if (types.contains(main.type)) return "副词条不能和主词条是同一项属性"
        val r = rel.level / 3
        for (s in subs) {
            val nm = HsrStats.typeLabel(HsrData.subAffixes[piece.subGroup]?.get(s.affix)?.type ?: "")
            if (s.count < 1 || s.count > 1 + r)
                return "「${nm}」的命中次数应为 1~${1 + r} 次（+${rel.level} 时，每条最多被强化命中 ${r} 次，加上初始 1 次）"
            if (s.step < 0 || s.step > 2 * s.count)
                return "「${nm}」的档位应在 0~${2 * s.count} 之间（每条命中最多 +2 档）"
        }
        val sum = subs.sumOf { it.count }
        val minTimes = max(0, piece.rarity - 2) + r
        val maxTimes = max(0, piece.rarity - 1) + r
        if (sum < minTimes || sum > maxTimes)
            return "副词条累计 ${sum} 次，不符合当前等级：+${rel.level} 的 ${piece.rarity} 星遗器应为 $minTimes~$maxTimes 次（初始 4 条各 1 次，每强化 3 级再命中 1 次）"
        if (subs.size != min(4, sum))
            return "副词条条数不对：累计 $sum 次时应填写 ${min(4, sum)} 条（最多 4 条）"
        return null
    }
}
