package com.gameshelper.app.wiki

/** 整合后的单条光锥推荐（BWIKI 流派与米游社推荐合并去重）。 */
data class UnifiedLightCone(
    val names: List<String>,
    val icon: String,
    val bwikiTag: String,   // 毕业 / 可选 / 备选；纯米游社条目为空
    val mysRating: Int,     // 米游社推荐度 1..5，未收录为 0
    val summary: String,    // BWIKI 简表简述
    val reason: String,     // BWIKI 详表理由
    val stats: String       // 米游社 生/攻/防
)

/**
 * 合并 BWIKI 流派光锥与米游社推荐度：
 * 1. 以 BWIKI 流派顺序为主（毕业/可选/备选 + 详细理由）；
 * 2. 同名光锥附加米游社推荐度（一组多个同名取最高星级）与面板数值；
 * 3. 米游社榜单里 BWIKI 未提及的光锥追加在末尾（标记来源为米游社）。
 * build 为 null（该角色没有 BWIKI 流派数据）时直接输出米游社榜单。
 */
fun mergeLightCones(
    build: WikiBuild?,
    loadout: WikiLoadout?,
    iconOf: (String) -> String = { "" }
): List<UnifiedLightCone> {
    val mysList = loadout?.lightcones.orEmpty()
    val mysByName = mysList.associateBy { it.name }
    val out = ArrayList<UnifiedLightCone>()
    val seen = HashSet<String>()
    build?.lightcones?.forEach { pick ->
        seen += pick.names
        val matched = pick.names.mapNotNull { mysByName[it] }
        out += UnifiedLightCone(
            names = pick.names,
            icon = matched.firstOrNull()?.icon?.takeIf { it.isNotEmpty() }
                ?: pick.names.firstOrNull()?.let { iconOf(it) }.orEmpty(),
            bwikiTag = pick.tag,
            mysRating = matched.maxOfOrNull { it.rating } ?: 0,
            summary = pick.summary,
            reason = pick.reason,
            stats = matched.firstOrNull { it.stats.isNotBlank() }?.stats.orEmpty()
        )
    }
    mysList.forEach { lc ->
        if (lc.name in seen) return@forEach
        seen += lc.name
        out += UnifiedLightCone(
            names = listOf(lc.name),
            icon = lc.icon,
            bwikiTag = "",
            mysRating = lc.rating,
            summary = "",
            reason = "",
            stats = lc.stats
        )
    }
    return out
}
