package com.gameshelper.app.hsr

import android.content.Context
import com.gameshelper.app.pack.PackAssets
import org.json.JSONArray
import org.json.JSONObject

/** 敌人库中的一只怪（enemies.json monsters[base]） */
data class HsrEnemyDef(
    val id: String,
    val name: String,
    val rank: String,
    val base: DoubleArray,
    val mod: DoubleArray,
    val add: DoubleArray,
    val levelGroup: Int,
    val eliteGroup: Int,
    val weakness: List<String>,
    val resistance: Map<String, Double>,
    val effectRes: Double,
    val atlas: Boolean = false,
    val icon: String = ""
)

data class HsrStageHalf(
    val level: Int,
    val levelGroup: Int,
    val eliteGroup: Int,
    val waves: List<List<String>>   // 波次 -> 怪物实例 id
)

data class HsrStageFloor(val id: String, val name: String, val halves: List<HsrStageHalf>)
data class HsrStage(val id: String, val name: String, val live: Boolean, val floors: List<HsrStageFloor>)

/** 行动轴/伤害试算用的敌人实例（已按等级系数算好属性） */
data class AxisEnemy(
    val id: String,
    val name: String,
    val level: Int,
    val spd: Double,
    val hp: Double,
    val atk: Double,
    val def: Double,
    val toughness: Double,
    val weakness: List<String>,
    val resistance: Map<String, Double>,
    val effectRes: Double,
    val isElite: Boolean,
    val icon: String = ""
)

data class SkillPart(val stat: String, val ratios: List<Double>, val target: String)

object EnemyDb {

    @Volatile
    private var loaded = false

    val monsters = HashMap<String, HsrEnemyDef>()
    val stageModes = LinkedHashMap<String, List<HsrStage>>()
    val allStages = ArrayList<Pair<String, HsrStage>>() // (modeKey, stage)

    /** 等级系数：levelGroup -> level -> [攻, 防, 血, 速, 韧] */
    private val levelTable = HashMap<String, HashMap<Int, DoubleArray>>()
    private val eliteTable = HashMap<String, DoubleArray>()

    /** damage_data.skills: charId -> actionKey -> parts */
    val dmgSkills = HashMap<String, Map<String, List<SkillPart>>>()

    @Synchronized
    fun ensure(ctx: Context) {
        if (loaded) return
        val enemiesRaw = PackAssets.readText(ctx, "hsr/enemies.json") ?: return

        runCatching {
            val e = JSONObject(enemiesRaw)
            e.optJSONObject("levels")?.let { lt ->
                val gk = lt.keys()
                while (gk.hasNext()) {
                    val g = gk.next()
                    val lo = lt.optJSONObject(g) ?: continue
                    val m = HashMap<Int, DoubleArray>()
                    val k = lo.keys()
                    while (k.hasNext()) {
                        val key = k.next()
                        val lv = key.toIntOrNull() ?: continue
                        val a = lo.optJSONArray(key) ?: continue
                        m[lv] = DoubleArray(a.length()) { i -> a.optDouble(i, 1.0) }
                    }
                    levelTable[g] = m
                }
            }
            e.optJSONObject("elites")?.let { el ->
                val k = el.keys()
                while (k.hasNext()) {
                    val g = k.next()
                    val a = el.optJSONArray(g) ?: continue
                    eliteTable[g] = DoubleArray(a.length()) { i -> a.optDouble(i, 1.0) }
                }
            }
            e.optJSONObject("monsters")?.let { mo ->
                val k = mo.keys()
                while (k.hasNext()) {
                    val id = k.next()
                    val o = mo.optJSONObject(id) ?: continue
                    val base = o.optJSONArray("base")
                    val mod = o.optJSONArray("mod")
                    val add = o.optJSONArray("add")
                    val weak = ArrayList<String>()
                    o.optJSONArray("weakness")?.let { wa -> for (i in 0 until wa.length()) weak += wa.optString(i) }
                    val res = HashMap<String, Double>()
                    o.optJSONObject("resistance")?.let { ro ->
                        val rk = ro.keys()
                        while (rk.hasNext()) { val kk = rk.next(); res[kk] = ro.optDouble(kk, 0.0) }
                    }
                    monsters[id] = HsrEnemyDef(
                        id = id,
                        name = o.optString("name"),
                        rank = o.optString("rank"),
                        base = DoubleArray(5) { i -> base?.optDouble(i, 0.0) ?: 0.0 },
                        mod = DoubleArray(5) { i -> mod?.optDouble(i, 1.0) ?: 1.0 },
                        add = DoubleArray(5) { i -> add?.optDouble(i, 0.0) ?: 0.0 },
                        levelGroup = o.optInt("levelGroup", 1),
                        eliteGroup = o.optInt("eliteGroup", 1),
                        weakness = weak,
                        resistance = res,
                        effectRes = o.optDouble("effectRes", 0.0),
                        atlas = o.optBoolean("atlas", false),
                        icon = o.optString("icon")
                    )
                }
            }
        }

        runCatching {
            val s = JSONObject(PackAssets.readText(ctx, "hsr/enemy_stages.json") ?: "{}")
            val modes = s.optJSONObject("modes") ?: JSONObject()
            val mk = modes.keys()
            while (mk.hasNext()) {
                val modeKey = mk.next()
                val arr = modes.optJSONArray(modeKey) ?: continue
                val list = ArrayList<HsrStage>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val floors = ArrayList<HsrStageFloor>()
                    o.optJSONArray("floors")?.let { fa ->
                        for (j in 0 until fa.length()) {
                            val fo = fa.optJSONObject(j) ?: continue
                            val halves = ArrayList<HsrStageHalf>()
                            fo.optJSONArray("halves")?.let { ha ->
                                for (k in 0 until ha.length()) {
                                    val ho = ha.optJSONObject(k) ?: continue
                                    val waves = ArrayList<List<String>>()
                                    ho.optJSONArray("waves")?.let { wa ->
                                        for (w in 0 until wa.length()) {
                                            val wArr = wa.optJSONArray(w) ?: continue
                                            val ids = ArrayList<String>()
                                            for (x in 0 until wArr.length()) ids += wArr.optString(x)
                                            waves += ids
                                        }
                                    }
                                    halves += HsrStageHalf(
                                        level = ho.optInt("level", 80),
                                        levelGroup = ho.optInt("levelGroup", 1),
                                        eliteGroup = ho.optInt("eliteGroup", 1),
                                        waves = waves
                                    )
                                }
                            }
                            floors += HsrStageFloor(fo.optString("id"), fo.optString("name"), halves)
                        }
                    }
                    val st = HsrStage(o.optString("id"), o.optString("name"), o.optBoolean("live", true), floors)
                    list += st
                    allStages += modeKey to st
                }
                stageModes[modeKey] = list
            }
        }

        runCatching {
            val d = JSONObject(PackAssets.readText(ctx, "hsr/damage_data.json") ?: "{}")
            val sk = d.optJSONObject("skills") ?: JSONObject()
            val ck = sk.keys()
            while (ck.hasNext()) {
                val cid = ck.next()
                val co = sk.optJSONObject(cid) ?: continue
                val map = HashMap<String, List<SkillPart>>()
                val ak = co.keys()
                while (ak.hasNext()) {
                    val actionKey = ak.next()
                    val ao = co.optJSONObject(actionKey) ?: continue
                    val parts = ArrayList<SkillPart>()
                    ao.optJSONArray("parts")?.let { pa ->
                        for (i in 0 until pa.length()) {
                            val p = pa.optJSONObject(i) ?: continue
                            val ratios = ArrayList<Double>()
                            p.optJSONArray("ratio")?.let { ra -> for (j in 0 until ra.length()) ratios += ra.optDouble(j, 0.0) }
                            parts += SkillPart(p.optString("stat", "atk"), ratios, p.optString("target", "main"))
                        }
                    }
                    map[actionKey] = parts
                }
                dmgSkills[cid] = map
            }
        }
        loaded = true
    }

    /** 资源包安装 / 更新后强制重新加载。 */
    @Synchronized
    fun reload(ctx: Context) {
        loaded = false
        monsters.clear()
        stageModes.clear()
        allStages.clear()
        levelTable.clear()
        eliteTable.clear()
        dmgSkills.clear()
        ensure(ctx)
    }

    val isLoaded: Boolean get() = loaded

    private fun levelCoef(levelGroup: Int, level: Int): DoubleArray {
        val m = levelTable[levelGroup.toString()] ?: return DoubleArray(5) { 1.0 }
        return m[level] ?: m[m.keys.maxOrNull() ?: 1] ?: DoubleArray(5) { 1.0 }
    }

    private fun eliteCoef(eliteGroup: Int): DoubleArray =
        eliteTable[eliteGroup.toString()] ?: DoubleArray(5) { 1.0 }

    /** 属性 = (基础 × 修正 + 固定加值) × 等级系数 × 精英系数；顺序 [攻, 防, 血, 速, 韧] */
    fun statsOf(def: HsrEnemyDef, level: Int, levelGroup: Int, eliteGroup: Int): DoubleArray {
        val lc = levelCoef(levelGroup, level)
        val ec = eliteCoef(eliteGroup)
        return DoubleArray(5) { i ->
            (def.base[i] * def.mod[i] + def.add[i]) * (lc.getOrElse(i) { 1.0 }) * (ec.getOrElse(i) { 1.0 })
        }
    }

    fun buildWave(ids: List<String>, level: Int, levelGroup: Int, eliteGroup: Int): List<AxisEnemy> {
        val out = ArrayList<AxisEnemy>()
        for (id in ids) {
            val d = monsters[id]
            if (d == null) {
                out += AxisEnemy(id, "未知敌人 $id", level, 100.0, 1000.0, 0.0, 0.0, 0.0, emptyList(), emptyMap(), 0.0, false)
                continue
            }
            val st = statsOf(d, level, levelGroup, eliteGroup)
            val hp = st[2]
            val ec = eliteCoef(eliteGroup)
            val toughness = st[4]
            out += AxisEnemy(
                id = id, name = d.name, level = level,
                spd = st[3].let { if (it <= 0.0) 100.0 else it },
                hp = hp, atk = st[0], def = st[1], toughness = toughness,
                weakness = d.weakness, resistance = d.resistance, effectRes = d.effectRes,
                isElite = d.rank != "minion" || (ec.size > 2 && ec[2] > 1.05),
                icon = d.icon
            )
        }
        return out
    }

    private fun axisEnemyOf(d: HsrEnemyDef, level: Int, levelGroup: Int, eliteGroup: Int): AxisEnemy {
        val st = statsOf(d, level, levelGroup, eliteGroup)
        val ec = eliteCoef(eliteGroup)
        return AxisEnemy(
            id = d.id, name = d.name, level = level,
            spd = st[3].let { if (it <= 0.0) 100.0 else it },
            hp = st[2], atk = st[0], def = st[1], toughness = st[4],
            weakness = d.weakness, resistance = d.resistance, effectRes = d.effectRes,
            isElite = d.rank != "minion" || (ec.size > 2 && ec[2] > 1.05),
            icon = d.icon
        )
    }

    /** 按原版：只有 atlas=true 的怪物进入「自己挑怪」搜索 */
    fun searchMonsters(query: String, limit: Int = 30): List<HsrEnemyDef> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<HsrEnemyDef>()
        for (d in monsters.values) {
            if (!d.atlas) continue
            if (!d.name.contains(q, ignoreCase = true)) continue
            out += d
            if (out.size >= limit) break
        }
        return out
    }

    fun pickEnemy(monsterId: String, level: Int): AxisEnemy? {
        val d = monsters[monsterId] ?: return null
        return axisEnemyOf(d, level.coerceIn(1, 120), d.levelGroup, d.eliteGroup)
    }

    fun dummyEnemy(level: Int, spd: Double): AxisEnemy = AxisEnemy(
        id = "dummy", name = "木桩", level = level,
        spd = spd.coerceAtLeast(1.0), hp = 1_000_000_000.0, atk = 0.0, def = 0.0,
        toughness = 0.0, weakness = emptyList(), resistance = emptyMap(), effectRes = 0.0,
        isElite = false,
        icon = "/modules/honkai-star-rail/assets/enemies/baaf012991b425a6.webp"
    )

    // ---------- 关卡 / 模式 / 上下半（对齐原版 enemy_stages 的选择与展示） ----------

    val stageModeNames: Map<String, String> = linkedMapOf(
        "moc" to "混沌回忆",
        "story" to "虚构叙事",
        "boss" to "末日幻影",
        "peak" to "异相仲裁"
    )

    fun stageModeName(modeKey: String): String = stageModeNames[modeKey] ?: modeKey

    fun liveStages(modeKey: String): List<HsrStage> =
        stageModes[modeKey].orEmpty().filter { it.live }

    fun floorDisplayName(stage: HsrStage, floor: HsrStageFloor): String {
        val full = floor.name.trim()
        return if (full.startsWith(stage.name)) {
            full.substring(stage.name.length).trimStart('·', '•', '・', ' ', '　')
        } else full
    }

    fun halfLabels(modeKey: String, floor: HsrStageFloor): List<String> {
        val count = floor.halves.size.coerceAtLeast(1)
        val numerals = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九", "十")
        return when {
            count == 1 -> listOf("整场")
            modeKey == "boss" -> List(count) { "节点${numerals.getOrElse(it) { (it + 1).toString() }}" }
            count == 2 -> listOf("上半", "下半")
            else -> List(count) { "第 ${it + 1} 队" }
        }
    }

    fun floorBossNames(floor: HsrStageFloor): String {
        val names = LinkedHashSet<String>()
        for (half in floor.halves) {
            for (wave in half.waves) {
                for (id in wave) {
                    val d = monsters[id] ?: continue
                    if (d.rank == "boss") names += d.name
                }
            }
        }
        return names.joinToString(" / ")
    }

    fun floorLabel(stage: HsrStage, floor: HsrStageFloor): String {
        val base = floorDisplayName(stage, floor)
        val bosses = floorBossNames(floor)
        return if (bosses.isNotBlank()) "$base · $bosses" else base
    }

    /** 原版默认选关：最新一期 live 关卡，层数优先「其十二」否则最后一层（排除星启） */
    fun defaultStageForMode(modeKey: String): Pair<HsrStage, Int>? {
        val stage = liveStages(modeKey).lastOrNull() ?: return null
        val floors = stage.floors.filter { !it.name.contains("星启") }.ifEmpty { stage.floors }
        val idx = floors.indexOfFirst { it.name.endsWith("其十二") }
        val chosen = if (idx >= 0) floors[idx] else floors.lastOrNull() ?: return null
        return stage to stage.floors.indexOf(chosen).coerceAtLeast(0)
    }

    /** 某个半场的全部波次（每波一组敌人） */
    fun stageWaves(floor: HsrStageFloor, halfIdx: Int): List<List<AxisEnemy>> {
        val half = floor.halves.getOrNull(halfIdx) ?: floor.halves.firstOrNull() ?: return emptyList()
        return half.waves.map { wave -> buildWave(wave, half.level, half.levelGroup, half.eliteGroup) }
    }

    /** 敌人行动时间线（每只按 10000/速度 循环） */
    fun enemyEvents(enemies: List<AxisEnemy>, mode: HsrMode, maxAv: Double): List<AxisEvent> {
        val out = ArrayList<AxisEvent>()
        enemies.forEachIndexed { idx, e ->
            var av = AxisEngine.DISTANCE / e.spd.coerceAtLeast(1.0)
            var guard = 0
            while (av <= maxAv + 1e-9 && guard++ < 60) {
                out += AxisEvent(
                    av = av, cycle = mode.cycleOf(av), memberIdx = -1,
                    kind = ActKind.BASIC, energyAfter = 0.0, spAfter = 0,
                    enemyIdx = idx, enemyName = e.name, enemyIcon = e.icon
                )
                av += AxisEngine.DISTANCE / e.spd.coerceAtLeast(1.0)
            }
        }
        return out
    }
}

/** 伤害试算（期望值，仅供排轴参考） */
object DamageCalc {
    private fun dmgStat(element: String): String = when (element) {
        "Physical" -> "dmgPhysical"
        "Fire" -> "dmgFire"
        "Ice" -> "dmgIce"
        "Thunder" -> "dmgLightning"
        "Wind" -> "dmgWind"
        "Quantum" -> "dmgQuantum"
        "Imaginary" -> "dmgImaginary"
        else -> "dmgAll"
    }

    fun actionKey(kind: ActKind): String = when (kind) {
        ActKind.BASIC -> "basic"
        ActKind.SKILL -> "skill"
        ActKind.ULT -> "ultimate"
    }

    /** 期望单次伤害（对单个目标）：基础区 × 暴击 × 增伤 × 防御 × 抗性 × 韧性 */
    fun expected(
        panel: PanelResult,
        charElement: String,
        charId: String,
        charLevel: Int,
        kind: ActKind,
        skillLevel: Int,
        enemy: AxisEnemy
    ): Double {
        val parts = EnemyDb.dmgSkills[charId]?.get(actionKey(kind)) ?: return 0.0
        if (parts.isEmpty()) return 0.0
        var base = 0.0
        for (p in parts) {
            val statVal = panel.total(p.stat)
            val ratio = p.ratios.getOrNull((skillLevel - 1).coerceAtLeast(0)) ?: p.ratios.lastOrNull() ?: 0.0
            base += statVal * ratio
        }
        if (base <= 0.0) return 0.0
        val crit = 1.0 + panel.total("critRate").coerceIn(0.0, 1.0) * panel.total("critDmg")
        val bonus = 1.0 + panel.total(dmgStat(charElement)) + panel.total("dmgAll")
        val defMult = (charLevel + 20.0) / ((charLevel + 20.0) + (enemy.level + 20.0))
        val res = if (enemy.weakness.contains(charElement)) 0.0 else (enemy.resistance[charElement] ?: 0.2)
        val resMult = (1.0 - res).coerceAtLeast(0.0)
        val toughMult = if (enemy.toughness > 0.01) 0.9 else 1.0
        return base * crit * bonus * defMult * resMult * toughMult
    }
}
