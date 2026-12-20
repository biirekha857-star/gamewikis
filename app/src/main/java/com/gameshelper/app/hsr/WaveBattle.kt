package com.gameshelper.app.hsr

import kotlin.math.min

/**
 * 多波次敌人结算：按我方行动造成的期望伤害推进波次。
 * - 每波敌人从进入该波的时间点开始按 10000/速度 排队行动；
 * - 当前波敌人总生命被打空后，下一波立即入场（首个行动时间为入场 AV + 10000/速度）；
 * - 不模拟敌方伤害与我方减员，只用于把波次推进反映到行动轴和伤害报表。
 */
object WaveBattle {
    private const val DIST = 10000.0

    private fun waveHp(wave: List<AxisEnemy>): Double =
        wave.sumOf { if (it.hp > 0.0) it.hp else 1.0 }

    fun merge(
        player: List<AxisEvent>,
        waves: List<List<AxisEnemy>>,
        panels: List<PanelResult?>,
        members: List<AxisMember>,
        mode: HsrMode,
        maxAv: Double,
        targetOf: ((AxisEvent) -> AxisEnemy?)? = null
    ): List<AxisEvent> {
        val validWaves = waves.filter { it.isNotEmpty() }
        if (validWaves.isEmpty()) return player

        val out = ArrayList<AxisEvent>(player.size + 64)
        var waveIdx = 0
        var current = validWaves[0]
        var remainHp = waveHp(current)
        var cleared = false

        // 当前波每只敌人的下一次行动 AV
        var nextAv = DoubleArray(current.size) { DIST / current[it].spd.coerceAtLeast(1.0) }

        fun rebaseWave(newIdx: Int, fromAv: Double) {
            current = validWaves[newIdx]
            nextAv = DoubleArray(current.size) { fromAv + DIST / current[it].spd.coerceAtLeast(1.0) }
        }

        fun emitEnemiesUntil(limit: Double) {
            if (cleared) return
            var guard = 0
            while (guard++ < 2000) {
                var best = -1
                for (i in current.indices) {
                    if (nextAv[i] <= limit + 1e-9 && (best < 0 || nextAv[i] < nextAv[best] - 1e-9)) best = i
                }
                if (best < 0) break
                val av = nextAv[best]
                out += AxisEvent(
                    av = av,
                    cycle = mode.cycleOf(av),
                    memberIdx = -1,
                    kind = ActKind.BASIC,
                    energyAfter = 0.0,
                    spAfter = 0,
                    enemyIdx = best,
                    enemyName = current[best].name,
                    enemyIcon = current[best].icon
                )
                nextAv[best] += DIST / current[best].spd.coerceAtLeast(1.0)
            }
        }

        for (ev in player) {
            emitEnemiesUntil(ev.av - 1e-7)
            out += ev
            if (ev.enemyName != null) continue
            if (waveIdx >= validWaves.size || remainHp <= 0.0) continue

            val p = panels.getOrNull(ev.memberIdx) ?: continue
            val m = members.getOrNull(ev.memberIdx) ?: continue
            val target = targetOf?.invoke(ev)?.takeIf { te -> current.any { it.id == te.id && it.level == te.level } }
                ?: current.firstOrNull()
            if (target == null) continue
            val lv = m.skillLevels[when (ev.kind) {
                ActKind.BASIC -> "basic"
                ActKind.SKILL -> "skill"
                ActKind.ULT -> "ult"
            }] ?: 1
            var dmg = DamageCalc.expected(p, m.element, m.charId, m.level, ev.kind, lv, target)
            if (dmg <= 0.0) continue

            while (dmg > 0.0 && waveIdx < validWaves.size) {
                if (dmg < remainHp) {
                    remainHp -= dmg
                    dmg = 0.0
                } else {
                    dmg -= remainHp
                    remainHp = 0.0
                    if (waveIdx + 1 >= validWaves.size) {
                        cleared = true
                        break
                    }
                    waveIdx++
                    val nextWave = validWaves[waveIdx]
                    out += AxisEvent(
                        av = ev.av,
                        cycle = mode.cycleOf(ev.av),
                        memberIdx = -1,
                        kind = ActKind.BASIC,
                        energyAfter = 0.0,
                        spAfter = 0,
                        enemyIdx = -3,
                        enemyName = "第 ${waveIdx + 1} 波 · ${nextWave.joinToString("、") { it.name }}",
                        enemyIcon = nextWave.firstOrNull()?.icon ?: ""
                    )
                    rebaseWave(waveIdx, ev.av)
                    remainHp = waveHp(nextWave)
                }
            }
        }
        if (!cleared) emitEnemiesUntil(maxAv)

        return out.sortedWith(
            compareBy<AxisEvent> { it.av }
                .thenBy { if (it.enemyIdx == -3) 0 else if (it.enemyIdx >= 0) 2 else 1 }
                .thenBy { it.memberIdx }
        )
    }
}
