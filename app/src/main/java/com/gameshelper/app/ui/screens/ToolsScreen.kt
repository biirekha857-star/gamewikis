package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.GroupLabel
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiMeta

// ---------------- 工具箱首页 ----------------

private data class ToolSpec(
    val title: String,
    val desc: String,
    val onClick: () -> Unit
)

private data class ToolGroup(
    val label: String,
    val items: List<ToolSpec>
)

@Composable
fun ToolHubScreen(
    meta: WikiMeta,
    onBack: (() -> Unit)? = null,
    onOpenRoster: () -> Unit,
    onOpenRelicLib: () -> Unit,
    onOpenAxis: () -> Unit,
    onOpenOdyssey: () -> Unit,
    onOpenVideos: () -> Unit,
    onOpenRecords: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenPanel: () -> Unit,
    onOpenGachaLinks: () -> Unit,
    onOpenTrainPlan: () -> Unit = {},
    onOpenRelicScore: () -> Unit = {},
    onOpenGachaPlan: () -> Unit = {},
    onOpenEndgameGuide: () -> Unit = {},
    onOpenBuildCompare: () -> Unit = {}
) {
    val groups = listOf(
        ToolGroup(
            "角色与装备",
            listOf(
                ToolSpec("角色面板计算", "组合等级、行迹、光锥与遗器，实时计算完整面板并查看属性来源。", onOpenPanel),
                ToolSpec("我的角色", "管理已拥有角色、配装与多套培养方案，支持米游社导入。", onOpenRoster),
                ToolSpec("养成规划", "按目标等级与行迹，估算还差多少经验、信用点与培养材料。", onOpenTrainPlan),
                ToolSpec("遗器", "五星遗器库：按等级校验词条，录入、穿脱并查看套装效果。", onOpenRelicLib),
                ToolSpec("遗器评分", "按角色配装推荐计算有效词条，判断遗器值得强化还是当狗粮。", onOpenRelicScore),
                ToolSpec("配装对比", "对比光锥、叠影与已保存配装方案的属性差异。", onOpenBuildCompare)
            )
        ),
        ToolGroup(
            "队伍与攻略",
            listOf(
                ToolSpec("行动轴", "编队、自动轴与手动排轴同页：敌人配置、伤害报表与配速求解。", onOpenAxis),
                ToolSpec("我见奇旅", "选出战池并逐幕安排四人队伍，支持一键配队与带到行动轴。", onOpenOdyssey),
                ToolSpec("高难关卡", "当期混沌回忆 / 虚构叙事 / 末日幻影的机制、敌人弱点与配队入口。", onOpenEndgameGuide),
                ToolSpec("攻略视频", "按类型、模式与期数筛选攻略视频，点卡片跳转 B 站播放。", onOpenVideos),
                ToolSpec("角色顶分", "浏览角色顶分阵容快照，查看配装与命座并一键存入编队。", onOpenRecords)
            )
        ),
        ToolGroup(
            "数据与工具",
            listOf(
                ToolSpec("抽卡分析", "获取米家三游抽卡记录并分析出金率、UP 花费与五星历史。", onOpenGachaLinks),
                ToolSpec("抽卡规划", "看当前垫抽与大保底状态，估算到目标卡池保底还差多少抽 / 星琼 / 天。", onOpenGachaPlan),
                ToolSpec("存档管理", "把角色、遗器、光锥、编队与行动轴导出 JSON 备份，换机一键恢复。", onOpenBackup)
            )
        )
    )

    var counter = 0
    val numberedGroups = groups.map { group ->
        group to group.items.map { tool -> tool to (++counter) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp)
    ) {
        if (onBack != null) {
            item(key = "top") { ScreenTopBar("工具箱", onBack = onBack) }
            item { Spacer(Modifier.height(8.dp)) }
        }
        item(key = "heading") {
            PageHeading("TOOLS & PLANNING", "工具箱", "让配装、计算与规划更直观。")
            Spacer(Modifier.height(20.dp))
        }
        numberedGroups.forEach { (group, entries) ->
            item(key = "label-${group.label}") {
                GroupLabel(group.label)
            }
            item(key = "card-${group.label}") {
                EditorialCard(radius = 15.dp) {
                    Column(Modifier.padding(horizontal = 14.dp)) {
                        entries.forEachIndexed { index, (tool, no) ->
                            ToolRow(no = no, tool = tool)
                            if (index != entries.lastIndex) Hairline()
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun ToolRow(no: Int, tool: ToolSpec) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = tool.onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            no.toString().padStart(2, '0'),
            color = Accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(24.dp).padding(top = 2.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(tool.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(tool.desc, color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
        Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
    }
}
