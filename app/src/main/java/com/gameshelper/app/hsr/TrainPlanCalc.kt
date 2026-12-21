package com.gameshelper.app.hsr

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * 养成规划估算（按五星角色通用数值；四星会略低）。
 * 角色 1→80 累计经验 / 信用点按社区通用总量表分段估算：
 *   1→60 ≈ 1,720,000 exp；60→70 ≈ 1,327,000；70→80 ≈ 2,763,000（合计 5,810,000）
 *   升级信用点 ≈ 经验 × 0.1（1→80 约 580,000）；晋阶另计（20/30/40/50/60/70 共 308,000）
 */
object TrainPlanCalc {
    const val BOOK_EXP = 20_000.0

    data class AscCost(
        val index: Int,          // 第几次晋阶（1..6，对应 20/30/40/50/60/70 级）
        val credit: Int,
        val mobLow: Int = 0,
        val mobMid: Int = 0,
        val mobHigh: Int = 0,
        val stagnant: Int = 0
    )

    val ascCosts = listOf(
        AscCost(1, 4_000, mobLow = 5),
        AscCost(2, 8_000, mobLow = 10),
        AscCost(3, 16_000, mobMid = 6, stagnant = 3),
        AscCost(4, 40_000, mobMid = 9, stagnant = 7),
        AscCost(5, 80_000, mobHigh = 6, stagnant = 20),
        AscCost(6, 160_000, mobHigh = 9, stagnant = 35)
    )

    // (起始等级, 结束等级, 该段累计经验)
    private val bands = listOf(
        Triple(1, 60, 1_720_000.0),
        Triple(60, 70, 1_327_000.0),
        Triple(70, 80, 2_763_000.0)
    )

    fun expNeeded(from: Int, to: Int): Double {
        val a = from.coerceIn(1, 80)
        val b = to.coerceIn(1, 80)
        if (b <= a) return 0.0
        var total = 0.0
        for ((s, e, bandExp) in bands) {
            val lo = maxOf(a, s)
            val hi = minOf(b, e)
            if (hi > lo) total += bandExp * (hi - lo) / (e - s)
        }
        return total
    }

    fun booksFor(exp: Double): Int = ceil(exp / BOOK_EXP).toInt()
    fun creditForExp(exp: Double): Int = (exp * 0.1).roundToInt()

    /** 角色当前晋阶 → 目标等级：返回还需补的晋阶项。 */
    fun ascNeeded(currentPromotion: Int, targetLevel: Int): List<AscCost> {
        val targetPromo = defaultPromotion(targetLevel)
        return ascCosts.filter { it.index > currentPromotion && it.index <= targetPromo }
    }

    fun ascLevel(index: Int): Int = 20 + (index - 1) * 10

    /** 行迹补满参考（四技能 10 级 + 三额外能力 + 全部属性节点，五星角色通用）。 */
    object TraceRef {
        const val CREDIT = 3_000_000
        const val FATE = 8
        const val WEEKLY = 12
        const val TRACE_LOW = 18
        const val TRACE_MID = 69
        const val TRACE_HIGH = 139
        const val MOB_LOW = 41
        const val MOB_MID = 56
        const val MOB_HIGH = 73
    }
}
