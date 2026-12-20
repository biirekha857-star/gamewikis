package com.gameshelper.app.hsr

import org.json.JSONObject

/** 存档备份：角色/遗器库/光锥库/编队/轴 一份 JSON 导出与导入 */
object BackupManager {
    private const val APP = "evernight-hsr-toolbox"
    private const val VER = 1

    fun export(roster: RosterStore, team: TeamStore, axis: AxisSaveStore): String {
        val root = JSONObject()
        root.put("app", APP)
        root.put("kind", "hsr-backup")
        root.put("version", VER)
        root.put("roster", roster.rawSnapshot())
        root.put("teams", team.rawSnapshot())
        root.put("axes", axis.rawSnapshot())
        return root.toString(1)
    }

    /** 导入备份文本，返回结果提示文案 */
    fun import(text: String, roster: RosterStore, team: TeamStore, axis: AxisSaveStore): String {
        return runCatching {
            val root = JSONObject(text)
            if (root.optString("app") != APP || root.optString("kind") != "hsr-backup") {
                return "这不是工具箱的存档备份文件（需要「存档管理」里导出的 JSON）。"
            }
            roster.replaceFrom(root.optJSONObject("roster") ?: JSONObject())
            team.replaceFrom(root.optJSONObject("teams") ?: JSONObject())
            axis.replaceFrom(root.optJSONObject("axes") ?: JSONObject())
            "导入完成：角色 ${roster.characters.size} 名、遗器 ${roster.relics.size} 件、光锥 ${roster.lightcones.size} 把、编队 ${team.teams.size} 支、轴 ${axis.items.size} 份"
        }.getOrElse { "导入失败：${it.message}" }
    }
}
