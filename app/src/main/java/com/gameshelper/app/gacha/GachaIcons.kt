package com.gameshelper.app.gacha

import com.gameshelper.app.hsr.HsrData

/**
 * 抽卡记录物品名 → 本地图鉴图标（assets 路径）。
 * 角色按名字匹配 characters.json，光锥按名字匹配 lightcones.json；都匹配不到返回空串（显示占位）。
 */
object GachaIcons {

    private val lightconeByName: Map<String, String> by lazy {
        runCatching { HsrData.lightconeList.associate { it.name to it.id } }.getOrDefault(emptyMap())
    }

    private val charByName: Map<String, String> by lazy {
        runCatching { HsrData.characterList.associate { it.name to it.id } }.getOrDefault(emptyMap())
    }

    /** 兼容抽卡记录里的写法差异：去掉空格、全角括号→半角、「（巡猎）」这类后缀保留匹配。 */
    private fun norm(s: String): String =
        s.replace('（', '(').replace('）', ')').replace(" ", "").replace("·", "").replace("•", "").trim()

    fun iconFor(itemName: String): String {
        val n = norm(itemName)
        if (n.isEmpty()) return ""
        // 角色（含「开拓者 (记忆)」这类带命途后缀的）
        HsrData.characterByName(itemName)?.let { return HsrData.assetPath(it.icon) }
        charByName[n]?.let { id -> HsrData.character(id)?.let { return HsrData.assetPath(it.icon) } }
        // 光锥
        lightconeByName[itemName]?.let { id -> HsrData.lightcone(id)?.let { return HsrData.assetPath(it.icon) } }
        lightconeByName[n]?.let { id -> HsrData.lightcone(id)?.let { return HsrData.assetPath(it.icon) } }
        // 模糊：去掉括号后缀再匹配（如「银狼LV.999」只取「银狼」）
        val base = itemName.substringBefore('(').substringBefore('（').trim()
        if (base.isNotEmpty() && base != itemName) {
            HsrData.characterByName(base)?.let { return HsrData.assetPath(it.icon) }
            lightconeByName[base]?.let { id -> HsrData.lightcone(id)?.let { return HsrData.assetPath(it.icon) } }
        }
        return ""
    }
}
