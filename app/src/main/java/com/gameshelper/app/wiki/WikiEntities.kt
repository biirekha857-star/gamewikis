package com.gameshelper.app.wiki

/** 图鉴包的实体类型声明（meta.entry_types）：type 是 entries.type 的取值。 */
data class EntryTypeSpec(
    val type: String,
    val label: String,
    val count: Int
)

/** 统一 Wiki 数据包元信息（meta 表）。 */
data class WikiMeta(
    val gameId: String,
    val gameName: String,
    val shortName: String,
    val packVersion: String,
    val schemaVersion: Int,
    val builtAt: String,
    val source: String,
    val sourceUrl: String,
    val packageNames: List<String>,
    val equipLabel: String,
    val setLabel: String,
    val unitLabel: String,
    val dataNote: String,
    val countCharacters: Int,
    val countEquipment: Int,
    val countSets: Int,
    val countMaterials: Int,
    val countGuides: Int,
    val countBuilds: Int,
    val countBuildChars: Int,
    val countLoadouts: Int,
    /** 图鉴包（schema 101）：实体类型清单；HSR 包为空。非空时 App 进入通用图鉴模式。 */
    val entryTypes: List<EntryTypeSpec> = emptyList()
) {
    /** 是否为通用图鉴包（多游戏聚合的通用 schema）。 */
    val isCodexPack: Boolean get() = entryTypes.isNotEmpty()
}

/** 米游社「光锥推荐」条目：带推荐度星级与光锥面板数值。 */
data class WikiRecommendedLightCone(
    val name: String,
    val rating: Int,
    val stats: String,
    val wikiId: String,
    val icon: String = ""
)

/** 米游社「遗器推荐」一套方案。 */
data class WikiRelicLoadout(
    val tunnel: String,
    val planet: String,
    val rating: Int,
    val main: List<String>,
    val sub: String
)

/** 配队推荐：一个定位及其候选角色。 */
data class WikiTeam(
    val role: String,
    val members: List<String>
)

/** 米游社开拓者笔记角色页的配装推荐（光锥榜 + 遗器/词条 + 配队）。 */
data class WikiLoadout(
    val characterId: String,
    val source: String,
    val sourceUrl: String,
    val lightcones: List<WikiRecommendedLightCone>,
    val relics: List<WikiRelicLoadout>,
    val teams: List<WikiTeam> = emptyList()
)

/** 配装推荐中的光锥条目（可能是一组并列替代）。 */
data class WikiLightConePick(
    val names: List<String>,
    val tag: String,      // 毕业 / 可选 / 备选
    val summary: String,  // 简表简述
    val reason: String    // 详表推荐理由
)

data class WikiRelicPick(
    val type: String,     // 隧洞遗器 / 位面饰品
    val name: String,
    val count: String,    // 4件套 / 2件套
    val desc: String
)

/** 角色攻略中的一套配装流派（如「引爆辅C」「高速辅助」）。 */
data class WikiBuild(
    val id: String,
    val characterId: String,
    val buildName: String,
    val sort: Int,
    val lightcones: List<WikiLightConePick>,
    val relics: List<WikiRelicPick>,
    val stats: Map<String, String>,
    val sourceUrl: String
)

data class WikiCharacter(
    val id: String,
    val name: String,
    val rarity: Int,
    val element: String,
    val path: String,
    val role: String,
    val faction: String,
    val limited: Boolean,
    val tags: String,
    val soulTags: String,
    val titleText: String,
    val notes: String,
    val cv: String,
    val version: String,
    val sourceUrl: String,
    val icon: String = "",
    /** 80 级基础面板（不含光锥/遗器/行迹额外加成）。 */
    val baseHp: Int = 0,
    val baseAtk: Int = 0,
    val baseDef: Int = 0,
    val baseSpd: Int = 0,
    /** 终结技所需能量。 */
    val energy: Int = 0,
    /** 行迹加成描述（如「攻击力提高28%」）。 */
    val traceBonus: String = "",
    /** 各晋阶级前/后数值 JSON，供等级插值。 */
    val growthJson: String = "[]"
)

data class WikiEquipment(
    val id: String,
    val name: String,
    val kind: String,
    val rarity: Int,
    val path: String,
    val skillName: String,
    val skillEffect: String,
    val hp: Int,
    val atk: Int,
    val def: Int,
    val tags: String,
    val notes: String,
    val version: String,
    val obtain: String,
    val sourceUrl: String,
    val icon: String = ""
)

/** 星魂（1–6），含图标与说明。 */
data class WikiEidolon(
    val idx: Int,
    val name: String,
    val description: String,
    val icon: String
)

data class WikiSetPiece(
    val slot: String,
    val name: String,
    val desc: String
)

data class WikiSet(
    val id: String,
    val name: String,
    val category: String,
    val twoPiece: String,
    val fourPiece: String,
    val pieces: List<WikiSetPiece>,
    val tags: String,
    val version: String,
    val obtain: String,
    val sourceUrl: String,
    val icon: String = ""
)

data class WikiMaterial(
    val id: String,
    val name: String,
    val matType: String,
    val rarity: Int,
    val description: String,
    val notes: String,
    val obtain: String,
    val version: String,
    val sourceUrl: String,
    val icon: String = ""
)

data class WikiGuide(
    val id: String,
    val name: String,
    val title: String,
    val category: String,
    val source: String,
    val url: String,
    val description: String
)

data class SearchHit(
    val entityType: String,
    val entityId: String,
    val name: String,
    val extra: String
)

object WikiTypes {
    const val CHARACTER = "character"
    const val EQUIPMENT = "equipment"
    const val SET = "set"
    const val MATERIAL = "material"
    const val GUIDE = "guide"
}

/** 图鉴包通用条目：contentJson 是包内自定义结构（详情页按 schema 渲染）。 */
data class WikiEntry(
    val id: String,
    val type: String,
    val name: String,
    val subtitle: String,
    val category: String,
    val rarity: Int,
    val tags: String,
    val icon: String,
    val summary: String,
    val contentJson: String,
    val sourceUrl: String
)
