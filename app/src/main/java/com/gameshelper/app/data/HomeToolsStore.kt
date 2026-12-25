package com.gameshelper.app.data

import android.content.Context

/**
 * 首页「实用工具」自定义：按游戏保存用户勾选的工具 id（逗号分隔）。
 * - hsr 兼容旧 key（"ids"），新游戏用 "ids_<gameId>"。
 * - 未设置过时返回该游戏的默认列表（GameSpec.defaultHomeTools）。
 * - 用户把工具全部取消时保存空串，读取为空列表（区别于「从未设置」）。
 */
class HomeToolsStore(context: Context) {

    private val prefs = context.getSharedPreferences("home_tools", Context.MODE_PRIVATE)

    fun load(gameId: String = "hsr"): List<String> {
        val key = if (gameId == "hsr") "ids" else "ids_$gameId"
        val raw = prefs.getString(key, null) ?: return defaultFor(gameId)
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun save(ids: List<String>, gameId: String = "hsr") {
        val key = if (gameId == "hsr") "ids" else "ids_$gameId"
        prefs.edit().putString(key, ids.joinToString(",")).apply()
    }

    private fun defaultFor(gameId: String): List<String> =
        GameSpec.byId(gameId)?.defaultHomeTools ?: GameSpec.HSR.defaultHomeTools

    companion object {
        /** HSR 的默认首页布局（兼容旧引用）。 */
        val DEFAULT = listOf("panel", "axis", "relic", "roster")
    }
}
