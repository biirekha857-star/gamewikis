package com.gameshelper.app.data

import com.gameshelper.app.ui.screens.HomeToolSpec
import com.gameshelper.app.wiki.WikiMeta

/**
 * 多游戏聚合：每游戏的注册声明。
 *
 * - 「壳」内置：所有工具的 Kotlin 实现都编译在 APK 里，运行时不下载任何代码。
 * - 注册表决定「看得见」：只有出现在 [GameSpec.toolIds] 里的工具才会在该游戏的首页 / 工具箱渲染；
 *   HSR 专属工具（遗器库、行动轴…）注册在 hsr 名下，endfield 下根本不出现 —— 菜单层隔离。
 * - 数据层兜底：工具读数据统一走 WikiRepository（按当前游戏 db 查），HSR 工具在 endfield 包上
 *   找不到对应表也拿不到数据 —— 双重隔离。
 *
 * 新游戏接入 = 写一个 GameSpec 注册 + （可选）新增工具实现，旧游戏代码零改动。
 */
data class GameSpec(
    val gameId: String,
    val gameName: String,
    /** 该游戏可用的工具 id（HomeToolCatalog 的子集，顺序即工具箱展示顺序）。 */
    val toolIds: List<String>,
    /** 首页「实用工具」默认勾选（首次启动 / 未自定义时）。 */
    val defaultHomeTools: List<String>,
    /** 数据模式：HSR 专属表 or 通用图鉴（entries 表，多游戏聚合）。 */
    val dataMode: DataMode = DataMode.HsrTables
) {
    enum class DataMode { HsrTables, Codex }

    companion object {
        val HSR = GameSpec(
            gameId = "hsr",
            gameName = "崩坏：星穹铁道",
            toolIds = listOf(
                "panel", "roster", "train", "relic", "relicscore", "compare",
                "axis", "odyssey", "endgame", "videos", "records",
                "gacha", "gachaplan", "backup"
            ),
            defaultHomeTools = listOf("panel", "axis", "relic", "roster")
        )

        val ENDFIELD = GameSpec(
            gameId = "endfield",
            gameName = "明日方舟：终末地",
            toolIds = listOf(
                "codex", "pools"
            ),
            defaultHomeTools = listOf("codex", "pools"),
            dataMode = DataMode.Codex
        )

        private val REGISTRY = mapOf(HSR.gameId to HSR, ENDFIELD.gameId to ENDFIELD)

        fun byId(id: String): GameSpec? = REGISTRY[id]

        /** 当前生效的 GameSpec：注册表优先；未注册的新游戏包给一个通用声明（只开图鉴），以包形态定数据模式。 */
        fun resolve(meta: WikiMeta): GameSpec {
            val registered = byId(meta.gameId)
            return when {
                registered != null && meta.gameId == "hsr" && !meta.isCodexPack -> registered
                registered != null -> registered.copy(dataMode = DataMode.Codex)
                else -> GameSpec(
                    gameId = meta.gameId,
                    gameName = meta.gameName,
                    toolIds = listOf("codex"),
                    defaultHomeTools = listOf("codex"),
                    dataMode = if (meta.isCodexPack) DataMode.Codex else DataMode.HsrTables
                )
            }
        }
    }
}

/** 按游戏过滤后的工具目录（HomeToolCatalog 是全量「厨房」，GameSpec 决定每游戏上桌哪些菜）。 */
fun homeToolCatalogFor(spec: GameSpec): List<HomeToolSpec> =
    com.gameshelper.app.ui.screens.HomeToolCatalog.filter { it.id in spec.toolIds }
