package com.gameshelper.app.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import com.gameshelper.app.ui.AppIcons

/** 首页「实用工具」可自定义的工具目录（顺序即首页展示顺序，最靠前的一项作为主卡片）。 */
data class HomeToolSpec(
    val id: String,
    val title: String,
    val desc: String,
    val icon: ImageVector
)

val HomeToolCatalog: List<HomeToolSpec> = listOf(
    HomeToolSpec("panel", "角色面板计算", "整合等级、行迹与装备属性", AppIcons.Tools),
    HomeToolSpec("axis", "行动轴规划", "速度配置与行动顺序", AppIcons.Gauge),
    HomeToolSpec("relic", "遗器库", "词条录入与套装效果", AppIcons.Relic),
    HomeToolSpec("roster", "我的角色", "角色仓库与多套配装", AppIcons.Char),
    HomeToolSpec("train", "养成规划", "估算目标等级与行迹所需材料", AppIcons.Material),
    HomeToolSpec("relicscore", "遗器评分", "按配装推荐计算有效词条", AppIcons.Check),
    HomeToolSpec("compare", "配装对比", "对比光锥、叠影与配装属性差异", AppIcons.Build),
    HomeToolSpec("odyssey", "我见奇旅", "出战池与逐幕配队", AppIcons.Map),
    HomeToolSpec("endgame", "高难关卡", "当期机制、敌人弱点与配队入口", AppIcons.Quest),
    HomeToolSpec("videos", "攻略视频", "筛选攻略视频并应用内播放", AppIcons.Open),
    HomeToolSpec("records", "角色顶分", "浏览顶分阵容并一键存编队", AppIcons.Filter),
    HomeToolSpec("gacha", "抽卡分析", "出金率、UP 花费与五星历史", AppIcons.Chest),
    HomeToolSpec("gachaplan", "抽卡规划", "垫抽与大保底进度估算", AppIcons.Tune),
    HomeToolSpec("backup", "存档管理", "导出 JSON 备份，换机一键恢复", AppIcons.Build),
    // ---- 通用图鉴工具（多游戏聚合；由各游戏 GameSpec 决定是否展示） ----
    HomeToolSpec("codex", "游戏图鉴", "干员、武器、敌人、物品与卡池全图鉴", AppIcons.Guide),
    HomeToolSpec("pools", "卡池一览", "历史卡池、UP 干员与寻访规则", AppIcons.Chest)
)
