package com.gameshelper.app.wiki

import org.json.JSONArray
import org.json.JSONObject

/** 角色某一等级下的基础面板（白值，不含遗器加成）。 */
data class StatBlock(
    val hp: Int,
    val atk: Int,
    val def: Int,
    val spd: Int
)

/**
 * 米游社晋阶数据插值。growthJson 锚点：
 * [{"level":1,"pre":{},"post":{hp,atk,def}}, {"level":20,"pre":{...},"post":{...}}, ... {"level":70,...}]
 * 约定：level A 的 post 是晋阶后的值；相邻晋阶级之间线性增长；
 * 等级 B 的晋阶前值 preB = 线段终点，晋阶后跳变到 postB。
 */
object StatsMath {

    class Anchor(val level: Int, val pre: IntArray, val post: IntArray)

    /** 解析晋阶锚点列表（1 级起点 + 各晋阶级），80 级终值兜底。 */
    fun parseAnchors(growthJson: String, finalHp: Int, finalAtk: Int, finalDef: Int): MutableList<Anchor> {
        val anchors = mutableListOf<Anchor>()
        runCatching {
            val arr = JSONArray(growthJson)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val lv = o.optInt("level", 0)
                if (lv <= 0) continue
                fun read(name: String): IntArray {
                    val j = o.optJSONObject(name) ?: JSONObject()
                    return intArrayOf(j.optInt("hp", 0), j.optInt("atk", 0), j.optInt("def", 0))
                }
                val post = read("post")
                if (post.all { it == 0 }) continue
                anchors.add(Anchor(lv, read("pre"), post))
            }
        }
        // 80 级终值兜底（80 是终点，无 pre）
        if (anchors.none { it.level == 80 } && finalHp > 0) {
            anchors.add(Anchor(80, intArrayOf(0, 0, 0), intArrayOf(finalHp, finalAtk, finalDef)))
        }
        anchors.sortBy { it.level }
        return anchors
    }

    /** 返回 level 等级晋阶后的面板；spd 恒为基础速度。 */
    fun statsAtLevel(anchors: List<Anchor>, level: Int, baseSpd: Int): StatBlock {
        if (anchors.isEmpty()) return StatBlock(0, 0, 0, baseSpd)
        val lv = level.coerceIn(anchors.first().level, anchors.last().level)
        var idx = 0
        for (i in anchors.indices) {
            if (anchors[i].level <= lv) idx = i
        }
        val a = anchors[idx]
        if (idx == anchors.lastIndex || lv == a.level) {
            return StatBlock(a.post[0], a.post[1], a.post[2], baseSpd)
        }
        val b = anchors[idx + 1]
        // 线段：A.post → B.pre（B.pre 缺失时退化为 B.post）
        val pre = if (b.pre.all { it == 0 }) b.post else b.pre
        val t = (lv - a.level).toFloat() / (b.level - a.level).toFloat()
        fun lerp(from: Int, to: Int) = (from + (to - from) * t).toInt()
        return StatBlock(lerp(a.post[0], pre[0]), lerp(a.post[1], pre[1]), lerp(a.post[2], pre[2]), baseSpd)
    }

    /** 面板：角色基础 + 光锥基础（光锥属性为固定加值）。 */
    fun combine(ch: StatBlock, lc: StatBlock?): StatBlock = StatBlock(
        hp = ch.hp + (lc?.hp ?: 0),
        atk = ch.atk + (lc?.atk ?: 0),
        def = ch.def + (lc?.def ?: 0),
        spd = ch.spd
    )

    // ---------------- 配速 / 行动轴 ----------------

    /** 行动值：AV = 10000 / 速度。 */
    fun actionValue(spd: Double): Double = if (spd <= 0) Double.POSITIVE_INFINITY else 10000.0 / spd

    /** 在 horizonAv 行动值内（不含初始行动）的行动次数。 */
    fun actionsWithin(spd: Double, horizonAv: Double): Int {
        val av = actionValue(spd)
        return if (av.isInfinite()) 0 else (horizonAv / av).toInt()
    }
}
