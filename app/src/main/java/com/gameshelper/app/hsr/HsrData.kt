package com.gameshelper.app.hsr

import android.content.Context
import com.gameshelper.app.pack.PackAssets
import org.json.JSONArray
import org.json.JSONObject

/** 一条属性加成（对应原版数据的 {type, value}） */
data class StatProp(val type: String, val value: Double)

/** 角色/光锥的突破阶成长：hp/atk/def 都是 [基础值, 每级成长] */
data class HsrPromo(
    val hp: DoubleArray,
    val atk: DoubleArray,
    val def: DoubleArray,
    val spd: Double,
    val critRate: Double,
    val critDmg: Double
)

data class HsrCharacter(
    val id: String,
    val name: String,
    val rarity: Int,
    val path: String,
    val pathName: String,
    val element: String,
    val elementName: String,
    val baseSpeed: Double,
    val traceSpeed: Double,
    val promotions: List<HsrPromo>,
    val statTraces: Map<String, List<StatProp>>,
    val icon: String,
    val splash: String,
    val signatureCone: String?,
    val recommendedCones: List<String>,
    val releaseOrder: Int
)

data class HsrLightcone(
    val id: String,
    val name: String,
    val rarity: Int,
    val path: String,
    val pathName: String,
    val promotions: List<HsrPromo>,
    val panelProps: List<List<StatProp>>,
    val icon: String,
    val portrait: String,
    val skillName: String,
    val skillDesc: String,
    val skillParams: List<List<Double>>,
    val releaseOrder: Int
)

data class RelicPiece(
    val id: String,
    val setId: String,
    val slot: String,
    val rarity: Int,
    val mainGroup: String,
    val subGroup: String,
    val name: String
)

data class AffixDef(val type: String, val base: Double, val step: Double)

data class HsrRelicSet(
    val id: String,
    val name: String,
    val desc: List<String>,
    val properties: List<List<StatProp>>,
    val icon: String
)

data class HsrSkill(
    val key: String,
    val label: String,
    val name: String,
    val text: String,
    val icon: String,
    val enhancedText: String
)

data class HsrEidolon(
    val rank: Int,
    val name: String,
    val text: String,
    val icon: String,
    val image: String
)

/** 行动轴模式（modes.json）：首轮 / 每轮行动值、最大 T 数 */
data class HsrMode(
    val id: String,
    val name: String,
    val shortName: String,
    val firstCycleAV: Double,
    val cycleAV: Double,
    val maxT: Int,
    val note: String = "",
    val avPool: Double? = null
) {
    /** 总行动值：该模式首轮行动值 + T × 每轮行动值（0T = 只打第一轮） */
    fun totalAv(t: Int): Double = firstCycleAV + t * cycleAV

    /** 行动值所属轮次（0 起） */
    fun cycleOf(av: Double): Int =
        if (av <= firstCycleAV + 1e-9) 0 else Math.ceil((av - firstCycleAV) / cycleAV).toInt()
}

data class HsrCharSkills(
    val skills: List<HsrSkill>,
    val majorTraces: List<HsrSkill>
)

/**
 * 绯绯狐工具箱 HSR 模块数据（assets 目录 hsr 下的 json，数据版本 4.7）。
 * 全部为只读静态表；首次访问时加载一次。
 */
object HsrData {

    @Volatile
    private var loaded = false

    var characters: Map<String, HsrCharacter> = emptyMap()
        private set
    var characterList: List<HsrCharacter> = emptyList()
        private set
    var lightcones: Map<String, HsrLightcone> = emptyMap()
        private set
    var lightconeList: List<HsrLightcone> = emptyList()
        private set
    var pieces: Map<String, RelicPiece> = emptyMap()
        private set
    var mainAffixes: Map<String, Map<String, AffixDef>> = emptyMap()
        private set
    var subAffixes: Map<String, Map<String, AffixDef>> = emptyMap()
        private set
    var relicSets: Map<String, HsrRelicSet> = emptyMap()
        private set
    var skills: Map<String, HsrCharSkills> = emptyMap()
        private set
    var eidolons: Map<String, List<HsrEidolon>> = emptyMap()
        private set
    var eidolonLevels: Map<String, Map<String, Map<String, Int>>> = emptyMap()
        private set
    /** 角色能量上限（来自 axis_data.json） */
    var energyMax: Map<String, Int> = emptyMap()
        private set
    /** 角色回能：普攻 / 战技 / 终结技（来自 axis_data.json 的 energyGains） */
    var energyGains: Map<String, List<Int>> = emptyMap()
        private set
    /** 行动轴模式（来自 modes.json） */
    var modes: List<HsrMode> = emptyList()
        private set
    /** 默认轮次结构：首轮 AV / 每轮 AV */
    var defaultFirstCycleAV: Double = 150.0
        private set
    var defaultCycleAV: Double = 100.0
        private set
    var gameVersion: String = "4.7"
        private set
    private var relicPieceIcons: Map<String, String> = emptyMap()

    @Synchronized
    fun ensure(ctx: Context) {
        if (loaded) return
        // 资源包未安装时直接返回：不初始化任何字段，等下载完成后再 reload
        val charsRaw = PackAssets.readText(ctx, "hsr/characters.json") ?: return

        // ---- 角色 ----
        val chars = LinkedHashMap<String, HsrCharacter>()
        JSONArray(charsRaw).let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optString("id")
                val promos = ArrayList<HsrPromo>()
                o.optJSONArray("promotions")?.let { pa ->
                    for (j in 0 until pa.length()) {
                        val p = pa.getJSONObject(j)
                        promos += HsrPromo(
                            hp = pair(p.optJSONArray("hp")),
                            atk = pair(p.optJSONArray("atk")),
                            def = pair(p.optJSONArray("def")),
                            spd = p.optDouble("spd", 0.0),
                            critRate = p.optDouble("critRate", 0.05),
                            critDmg = p.optDouble("critDmg", 0.5)
                        )
                    }
                }
                val st = LinkedHashMap<String, List<StatProp>>()
                o.optJSONObject("statTraces")?.let { so ->
                    val keys = so.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        st[k] = propList(so.optJSONArray(k))
                    }
                }
                val rec = ArrayList<String>()
                o.optJSONArray("recommendedCones")?.let { ra ->
                    for (j in 0 until ra.length()) rec += ra.optString(j)
                }
                val ch = HsrCharacter(
                    id = id,
                    name = o.optString("name"),
                    rarity = o.optInt("rarity"),
                    path = o.optString("path"),
                    pathName = o.optString("pathName"),
                    element = o.optString("element"),
                    elementName = o.optString("elementName"),
                    baseSpeed = o.optDouble("baseSpeed", 0.0),
                    traceSpeed = o.optDouble("traceSpeed", 0.0),
                    promotions = promos,
                    statTraces = st,
                    icon = o.optString("icon"),
                    splash = o.optString("splash"),
                    signatureCone = o.optString("signatureCone").ifBlank { null },
                    recommendedCones = rec,
                    releaseOrder = o.optInt("releaseOrder")
                )
                chars[id] = ch
            }
        }
        characters = chars
        characterList = chars.values.toList()

        // ---- 光锥 ----
        val lcs = LinkedHashMap<String, HsrLightcone>()
        JSONArray(PackAssets.readText(ctx, "hsr/lightcones.json") ?: "[]").let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optString("id")
                val promos = ArrayList<HsrPromo>()
                o.optJSONArray("promotions")?.let { pa ->
                    for (j in 0 until pa.length()) {
                        val p = pa.getJSONObject(j)
                        promos += HsrPromo(
                            hp = pair(p.optJSONArray("hp")),
                            atk = pair(p.optJSONArray("atk")),
                            def = pair(p.optJSONArray("def")),
                            spd = 0.0, critRate = 0.0, critDmg = 0.0
                        )
                    }
                }
                val props = ArrayList<List<StatProp>>()
                o.optJSONArray("panelProps")?.let { pp ->
                    for (j in 0 until pp.length()) props += propList(pp.optJSONArray(j))
                }
                val sk = o.optJSONObject("skill")
                val params = ArrayList<List<Double>>()
                sk?.optJSONArray("params")?.let { pa ->
                    for (j in 0 until pa.length()) {
                        val a = pa.optJSONArray(j) ?: continue
                        val list = ArrayList<Double>()
                        for (k in 0 until a.length()) list += a.optDouble(k, 0.0)
                        params += list
                    }
                }
                lcs[id] = HsrLightcone(
                    id = id,
                    name = o.optString("name"),
                    rarity = o.optInt("rarity"),
                    path = o.optString("path"),
                    pathName = o.optString("pathName"),
                    promotions = promos,
                    panelProps = props,
                    icon = o.optString("icon"),
                    portrait = o.optString("portrait"),
                    skillName = sk?.optString("name") ?: "",
                    skillDesc = sk?.optString("desc") ?: "",
                    skillParams = params,
                    releaseOrder = o.optInt("releaseOrder")
                )
            }
        }
        lightcones = lcs
        lightconeList = lcs.values.toList()

        // ---- 遗器 ----
        val relicObj = JSONObject(PackAssets.readText(ctx, "hsr/relic_pieces.json") ?: "{}")
        val pieceMap = LinkedHashMap<String, RelicPiece>()
        relicObj.optJSONObject("pieces")?.let { po ->
            val keys = po.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = po.getJSONObject(k)
                pieceMap[k] = RelicPiece(
                    id = k,
                    setId = o.optString("setId"),
                    slot = o.optString("slot"),
                    rarity = o.optInt("rarity"),
                    mainGroup = o.optString("mainGroup"),
                    subGroup = o.optString("subGroup"),
                    name = o.optString("name")
                )
            }
        }
        pieces = pieceMap
        mainAffixes = affixGroups(relicObj.optJSONObject("mainAffixes"))
        subAffixes = affixGroups(relicObj.optJSONObject("subAffixes"))

        // ---- 遗器套装 ----
        val sets = LinkedHashMap<String, HsrRelicSet>()
        JSONArray(PackAssets.readText(ctx, "hsr/relic_sets.json") ?: "[]").let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optString("id")
                val desc = ArrayList<String>()
                o.optJSONArray("desc")?.let { da -> for (j in 0 until da.length()) desc += da.optString(j) }
                val props = ArrayList<List<StatProp>>()
                o.optJSONArray("properties")?.let { pa ->
                    for (j in 0 until pa.length()) props += propList(pa.optJSONArray(j))
                }
                sets[id] = HsrRelicSet(
                    id = id,
                    name = o.optString("name"),
                    desc = desc,
                    properties = props,
                    icon = o.optString("icon")
                )
            }
        }
        relicSets = sets

        // ---- 技能 / 星魂 ----
        val skl = LinkedHashMap<String, HsrCharSkills>()
        runCatching {
            val so = JSONObject(PackAssets.readText(ctx, "hsr/skills.json") ?: "{}")
            val co = so.optJSONObject("characters") ?: JSONObject()
            val keys = co.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = co.getJSONObject(k)
                skl[k] = HsrCharSkills(
                    skills = skillList(o.optJSONArray("skills")),
                    majorTraces = skillList(o.optJSONArray("majorTraces"))
                )
            }
        }
        skills = skl

        val eids = LinkedHashMap<String, List<HsrEidolon>>()
        runCatching {
            val eo = JSONObject(PackAssets.readText(ctx, "hsr/eidolons.json") ?: "{}")
            val keys = eo.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = eo.optJSONArray(k) ?: continue
                val list = ArrayList<HsrEidolon>()
                for (j in 0 until arr.length()) {
                    val o = arr.getJSONObject(j)
                    list += HsrEidolon(
                        rank = o.optInt("rank"),
                        name = o.optString("name"),
                        text = o.optString("text"),
                        icon = o.optString("icon"),
                        image = o.optString("image")
                    )
                }
                eids[k] = list
            }
        }
        eidolons = eids

        // 星魂加级表：{eidolonLevels:{charId:{rank:{skillKey:add}}}}
        val elv = LinkedHashMap<String, Map<String, Map<String, Int>>>()
        runCatching {
            val root = JSONObject(PackAssets.readText(ctx, "hsr/eidolon_levels.json") ?: "{}")
            val b = root.optJSONObject("eidolonLevels") ?: JSONObject()
            val keys = b.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val ranks = b.getJSONObject(k)
                val rankMap = LinkedHashMap<String, Map<String, Int>>()
                val rk = ranks.keys()
                while (rk.hasNext()) {
                    val r = rk.next()
                    val o = ranks.getJSONObject(r)
                    val sk2 = LinkedHashMap<String, Int>()
                    val k3 = o.keys()
                    while (k3.hasNext()) { val kk = k3.next(); sk2[kk] = o.optInt(kk) }
                    rankMap[r] = sk2
                }
                elv[k] = rankMap
            }
        }
        eidolonLevels = elv

        runCatching {
            val root = JSONObject(PackAssets.readText(ctx, "hsr/axis_data.json") ?: "{}")
            val co = root.optJSONObject("characters") ?: JSONObject()
            val em = HashMap<String, Int>()
            val eg = HashMap<String, List<Int>>()
            val keys = co.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = co.optJSONObject(k) ?: continue
                val emv = o.optInt("energyMax", 0)
                if (emv > 0) em[k] = emv
                val g = o.optJSONObject("energyGains")
                if (g != null) {
                    // [普攻, 战技, 终结技]
                    eg[k] = listOf(g.optInt("Normal", 20), g.optInt("BPSkill", 30), g.optInt("Ultra", 5))
                }
            }
            energyMax = em
            energyGains = eg
        }

        runCatching {
            val root = JSONObject(PackAssets.readText(ctx, "hsr/modes.json") ?: "{}")
            root.optJSONObject("cycles")?.let {
                defaultFirstCycleAV = it.optDouble("firstCycleAV", 150.0)
                defaultCycleAV = it.optDouble("cycleAV", 100.0)
            }
            val list = ArrayList<HsrMode>()
            root.optJSONArray("modes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list += HsrMode(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        shortName = o.optString("shortName").ifBlank { o.optString("name") },
                        firstCycleAV = o.optDouble("firstCycleAV", defaultFirstCycleAV),
                        cycleAV = o.optDouble("cycleAV", defaultCycleAV),
                        maxT = o.optInt("maxT", 3),
                        note = o.optString("note"),
                        avPool = if (o.has("avPool")) o.optDouble("avPool", 0.0) else null
                    )
                }
            }
            modes = list
        }

        runCatching {
            val di = JSONObject(PackAssets.readText(ctx, "hsr/data_info.json") ?: "{}")
            gameVersion = di.optString("gameVersion", "4.7")
        }
        runCatching {
            val o = JSONObject(PackAssets.readText(ctx, "hsr/relic_piece_icons.json") ?: "{}")
            val m = HashMap<String, String>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = o.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) m[k] = v
            }
            relicPieceIcons = m
        }
        loaded = true
    }

    /** 资源包安装 / 更新 / 移除后强制重新加载；资源包不存在时清空为默认空数据。 */
    @Synchronized
    fun reload(ctx: Context) {
        loaded = false
        characters = emptyMap()
        characterList = emptyList()
        lightcones = emptyMap()
        lightconeList = emptyList()
        pieces = emptyMap()
        mainAffixes = emptyMap()
        subAffixes = emptyMap()
        relicSets = emptyMap()
        skills = emptyMap()
        eidolons = emptyMap()
        eidolonLevels = emptyMap()
        energyMax = emptyMap()
        energyGains = emptyMap()
        modes = emptyList()
        defaultFirstCycleAV = 150.0
        defaultCycleAV = 100.0
        gameVersion = "4.7"
        relicPieceIcons = emptyMap()
        ensure(ctx)
    }

    val isLoaded: Boolean get() = loaded

    fun character(id: String): HsrCharacter? = characters[id]
    fun lightcone(id: String): HsrLightcone? = lightcones[id]
    fun piece(id: String): RelicPiece? = pieces[id]
    fun relicSet(id: String): HsrRelicSet? = relicSets[id]

    // ---------- 素材路径（全部为 assets 下相对路径，可直接交给 WikiIcon） ----------

    fun assetPath(raw: String?): String = raw?.trim()?.trimStart('/') ?: ""

    private fun normCharName(s: String): String =
        s.replace('（', '(').replace('）', ')')
            .replace("•", "").replace("·", "").replace("・", "").replace(" ", "").trim()

    fun characterByName(name: String?): HsrCharacter? {
        if (name.isNullOrBlank()) return null
        val n = normCharName(name)
        characters.values.firstOrNull { it.id == name || it.name == name || normCharName(it.name) == n }?.let { return it }
        // 兼容「开拓者 (记忆)」「三月七 (巡猎)」这类「名字 (命途)」写法
        val m = Regex("^(.+?)\\s*[（(]([^）)]+)[）)]\\s*$").find(name) ?: return null
        val base = normCharName(m.groupValues[1])
        val tag = m.groupValues[2].trim()
        return characters.values.firstOrNull { normCharName(it.name) == base && it.pathName == tag }
            ?: characters.values.firstOrNull { it.name.contains(tag) && normCharName(it.name).startsWith(base) }
    }

    fun characterIconPath(id: String? = null, name: String? = null): String {
        val ch = id?.let { character(it) } ?: characterByName(name)
        return assetPath(ch?.icon)
    }

    fun lightconeIconPath(id: String?): String = assetPath(id?.let { lightcone(it) }?.icon)
    fun relicSetIconPath(id: String?): String = assetPath(id?.let { relicSet(it) }?.icon)

    fun relicPieceIconPath(piece: RelicPiece?): String {
        if (piece == null) return ""
        val direct = relicPieceIcons[piece.name]
        if (!direct.isNullOrBlank()) return assetPath(direct)
        return relicSetIconPath(piece.setId)
    }

    private fun pair(a: JSONArray?): DoubleArray {
        if (a == null || a.length() < 2) return doubleArrayOf(0.0, 0.0)
        return doubleArrayOf(a.optDouble(0, 0.0), a.optDouble(1, 0.0))
    }

    private fun propList(a: JSONArray?): List<StatProp> {
        if (a == null) return emptyList()
        val out = ArrayList<StatProp>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            out += StatProp(o.optString("type"), o.optDouble("value", 0.0))
        }
        return out
    }

    private fun skillList(a: JSONArray?): List<HsrSkill> {
        if (a == null) return emptyList()
        val out = ArrayList<HsrSkill>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            out += HsrSkill(
                key = o.optString("key"),
                label = o.optString("label"),
                name = o.optString("name"),
                text = o.optString("text"),
                icon = o.optString("icon"),
                enhancedText = o.optString("enhancedText")
            )
        }
        return out
    }

    private fun affixGroups(o: JSONObject?): Map<String, Map<String, AffixDef>> {
        val out = LinkedHashMap<String, Map<String, AffixDef>>()
        if (o == null) return out
        val gk = o.keys()
        while (gk.hasNext()) {
            val g = gk.next()
            val go = o.optJSONObject(g) ?: continue
            val m = LinkedHashMap<String, AffixDef>()
            val ak = go.keys()
            while (ak.hasNext()) {
                val a = ak.next()
                val ao = go.optJSONObject(a) ?: continue
                m[a] = AffixDef(
                    type = ao.optString("type"),
                    base = ao.optDouble("base", 0.0),
                    step = ao.optDouble("step", 0.0)
                )
            }
            out[g] = m
        }
        return out
    }
}
