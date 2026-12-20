package com.gameshelper.app.hsr

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/** 行动轴里的一名角色（速度/回能取自角色面板与 axis_data） */
data class AxisMember(
    val charId: String,
    val name: String,
    val spd: Double,
    val energyMax: Int,
    val err: Double,
    val normalGain: Int,
    val skillGain: Int,
    val ultraGain: Int,
    val pathName: String,
    val elementName: String,
    val element: String = "",
    val level: Int = 80,
    val skillLevels: Map<String, Int> = emptyMap()
)

enum class ActKind(val label: String) { BASIC("普攻"), SKILL("战技"), ULT("终结技") }

data class AxisEvent(
    val av: Double,
    val cycle: Int,
    val memberIdx: Int,
    val kind: ActKind,
    val energyAfter: Double,
    val spAfter: Int,
    /** 该角色第几次常规回合（0 起，逐动改招定位；终结技为 -1） */
    val turnNo: Int = -1,
    /** 敌方行动标记（>=0 表示敌人，memberIdx = -1） */
    val enemyIdx: Int = -1,
    val enemyName: String? = null,
    /** 敌方图标（assets 路径） */
    val enemyIcon: String = ""
)

object AxisEngine {
    const val DISTANCE = 10000.0

    fun memberOf(rc: RosterCharacter): AxisMember? {
        val ch = HsrData.character(rc.id) ?: return null
        val panel = runCatching { HsrPanel.compute(rc) }.getOrNull()
        // 面板算不出来时不把角色从轴上踢掉：退回基础速度（含行迹速度）
        val spd = panel?.total("spd")?.takeIf { it > 0.0 && !it.isNaN() }
            ?: ((ch.promotions.getOrNull(rc.promotion) ?: ch.promotions.lastOrNull())?.spd ?: 0.0) + ch.traceSpeed
        val gains = HsrData.energyGains[rc.id] ?: listOf(20, 30, 5)
        val err = panel?.total("err")?.let { if (it <= 0.0) 1.0 else it } ?: 1.0
        return AxisMember(
            charId = rc.id,
            name = ch.name,
            spd = spd,
            energyMax = HsrData.energyMax[rc.id] ?: 120,
            err = err,
            normalGain = gains[0],
            skillGain = gains[1],
            ultraGain = gains[2],
            pathName = ch.pathName,
            elementName = ch.elementName,
            element = ch.element,
            level = rc.level,
            skillLevels = rc.skills
        )
    }

    fun fmtAv(v: Double): String {
        val r = floor(v * 10 + 0.000001) / 10.0
        return if (r == floor(r)) r.toLong().toString() else String.format(Locale.US, "%.1f", r)
    }

    /**
     * 自动出轴：默认「战技优先（无战技点则普攻）」，满能量自动接终结技。
     * prefer(memberIdx, turnNo) 可逐动改招（返回 null 走默认）。
     */
    fun buildAuto(
        members: List<AxisMember>,
        mode: HsrMode,
        t: Int,
        prefer: ((Int, Int) -> ActKind?)? = null
    ): List<AxisEvent> {
        if (members.isEmpty()) return emptyList()
        val sim = AxisSim(members, mode)
        val maxAv = mode.totalAv(t)
        val out = ArrayList<AxisEvent>()
        var guard = 0
        while (guard++ < 800) {
            val idx = sim.nextIdx()
            if (sim.nextAv[idx] > maxAv + 1e-9) break
            val turnNo = sim.turnCounts[idx]
            val want = prefer?.invoke(idx, turnNo) ?: if (sim.sp > 0) ActKind.SKILL else ActKind.BASIC
            val kind = if (want == ActKind.SKILL && sim.sp > 0) ActKind.SKILL else ActKind.BASIC
            out += sim.takeTurn(idx, kind)
        }
        return out
    }

    /** 阿哈时刻（队里有欢愉角色时）：每个轮开始时阿哈获得一个固定计入 20 笑点的额外回合 */
    fun ahaEvents(mode: HsrMode, t: Int): List<AxisEvent> {
        val maxAv = mode.totalAv(t)
        val out = ArrayList<AxisEvent>()
        var c = 0
        while (c < 60) {
            val av = if (c == 0) 0.0 else mode.firstCycleAV + (c - 1) * mode.cycleAV
            if (av > maxAv + 1e-9) break
            out += AxisEvent(
                av = av, cycle = mode.cycleOf(av), memberIdx = -1, kind = ActKind.BASIC,
                energyAfter = 0.0, spAfter = 0, enemyIdx = -2, enemyName = "阿哈时刻"
            )
            c++
        }
        return out
    }

    /** 配速表：各模式各 T 数下，达成 N 次行动所需速度（不计拉条） */
    fun speedPlan(mode: HsrMode, maxActions: Int = 8): List<Pair<Int, List<Double>>> {
        val out = ArrayList<Pair<Int, List<Double>>>()
        for (t in 0..mode.maxT) {
            val total = mode.totalAv(t)
            val need = (1..maxActions).map { n -> ceil(DISTANCE * n / total * 10 - 1e-9) / 10.0 }
            out += t to need
        }
        return out
    }
}

/**
 * 行动值模拟：AV = 10000 / 速度；每名角色按 nextAv 排队，行动后 +10000/速度。
 * 初始能量 = 50% 上限（混沌回忆等开局），回能 = 基础回能 × 能量恢复效率。
 */
class AxisSim(val members: List<AxisMember>, val mode: HsrMode) {

    val nextAv = DoubleArray(members.size) { AxisEngine.DISTANCE / members[it].spd.coerceAtLeast(1.0) }
    val energy = DoubleArray(members.size) { members[it].energyMax * 0.5 }
    var sp: Int = 3
    var steps: Int = 0
    val turnCounts = IntArray(members.size)
    private val spdMult = DoubleArray(members.size) { 1.0 }
    private var spdBuffTurns = IntArray(members.size)

    /** 本局触发的角色专属机制记录（供界面提示） */
    val notes = ArrayList<String>()

    fun nextIdx(): Int {
        var best = 0
        for (i in 1 until members.size) {
            if (nextAv[i] < nextAv[best] - 1e-9) best = i
        }
        return best
    }

    fun canUlt(idx: Int): Boolean = energy[idx] >= members[idx].energyMax - 1e-9

    private fun schedule(idx: Int, fromAv: Double) {
        val spd = (members[idx].spd * spdMult[idx]).coerceAtLeast(1.0)
        nextAv[idx] = fromAv + AxisEngine.DISTANCE / spd
    }

    private fun advanceTo(target: Int, to: Double) {
        if (nextAv[target] > to + 1e-9) nextAv[target] = to
    }

    private fun advancePct(target: Int, from: Double, pct: Double) {
        val remain = nextAv[target] - from
        if (remain > 1e-9) nextAv[target] = from + remain * (1.0 - pct)
    }

    private fun nextAlly(idx: Int): Int? {
        var best = -1
        for (i in members.indices) {
            if (i != idx && (best < 0 || nextAv[i] < nextAv[best] - 1e-9)) best = i
        }
        return if (best >= 0) best else null
    }

    /** 角色专属机制（首批：拉条/速度变化/额外回合类；其余角色按通用规则） */
    private fun applyRules(idx: Int, kind: ActKind, av: Double) {
        val id = members[idx].charId
        when (id) {
            "1102" -> if (kind == ActKind.SKILL) {
                // 希儿：战技后速度提高 25%，持续 2 回合
                spdMult[idx] = 1.25; spdBuffTurns[idx] = 2; schedule(idx, av)
                notes += "${members[idx].name}·战技加速25%"
            }
            "1101", "1313" -> if (kind == ActKind.SKILL) {
                // 布洛妮娅 / 星期日：战技使下一名队友行动提前 100%
                nextAlly(idx)?.let { t -> advanceTo(t, av); notes += "${members[idx].name}·拉条100%→${members[t].name}" }
            }
            "1306" -> if (kind == ActKind.SKILL) {
                // 花火：战技使下一名队友行动提前 50%
                nextAlly(idx)?.let { t -> advancePct(t, av, 0.5); notes += "${members[idx].name}·拉条50%→${members[t].name}" }
            }
            "1309" -> if (kind == ActKind.ULT) {
                // 知更鸟：终结技使我方全体立即行动
                for (i in members.indices) if (i != idx) advanceTo(i, av)
                notes += "${members[idx].name}·全队拉条100%"
            }
            "1217" -> if (kind == ActKind.ULT) {
                // 藿藿：终结技为我方全体恢复 20% 能量上限
                for (i in members.indices) if (i != idx) {
                    energy[i] = min(members[i].energyMax.toDouble(), energy[i] + 0.2 * members[i].energyMax * members[i].err)
                }
                notes += "${members[idx].name}·全队回能20%"
            }
            "1202" -> if (kind == ActKind.ULT) {
                // 停云：终结技为下一名队友恢复 50 点能量
                nextAlly(idx)?.let { t ->
                    energy[t] = min(members[t].energyMax.toDouble(), energy[t] + 50.0 * members[t].err)
                    notes += "${members[idx].name}·回能50→${members[t].name}"
                }
            }
        }
    }

    /** 常规回合：普攻/战技；若行动后满能量，自动接一次终结技（不耗回合） */
    fun takeTurn(idx: Int, want: ActKind): List<AxisEvent> {
        val m = members[idx]
        val av = nextAv[idx]
        var act = want
        if (act == ActKind.SKILL && sp <= 0) act = ActKind.BASIC
        if (act == ActKind.SKILL) sp = (sp - 1).coerceAtLeast(0) else sp = min(5, sp + 1)
        val gain = if (act == ActKind.SKILL) m.skillGain else m.normalGain
        energy[idx] = min(m.energyMax.toDouble(), energy[idx] + gain * m.err)
        val turnNo = turnCounts[idx]++
        val out = ArrayList<AxisEvent>(2)
        out += AxisEvent(av, mode.cycleOf(av), idx, act, energy[idx], sp, turnNo)
        if (spdBuffTurns[idx] > 0) {
            spdBuffTurns[idx]--
            if (spdBuffTurns[idx] == 0) spdMult[idx] = 1.0
        }
        if (energy[idx] >= m.energyMax - 1e-9) {
            energy[idx] = min(m.energyMax.toDouble(), m.ultraGain * m.err)
            out += AxisEvent(av, mode.cycleOf(av), idx, ActKind.ULT, energy[idx], sp)
            applyRules(idx, ActKind.ULT, av)
        }
        schedule(idx, av)
        applyRules(idx, act, av)
        steps++
        return out
    }

    /** 只放终结技（插大，不消耗本回合行动） */
    fun takeUlt(idx: Int): AxisEvent {
        val m = members[idx]
        val av = nextAv[idx]
        energy[idx] = min(m.energyMax.toDouble(), m.ultraGain * m.err)
        val ev = AxisEvent(av, mode.cycleOf(av), idx, ActKind.ULT, energy[idx], sp)
        applyRules(idx, ActKind.ULT, av)
        steps++
        return ev
    }
}
