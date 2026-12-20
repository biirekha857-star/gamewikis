package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiMeta

// ---------------- 工具箱首页 ----------------

@Composable
fun ToolHubScreen(
    meta: WikiMeta,
    onBack: () -> Unit,
    onOpenRoster: () -> Unit,
    onOpenRelicLib: () -> Unit,
    onOpenAxis: () -> Unit,
    onOpenOdyssey: () -> Unit,
    onOpenVideos: () -> Unit,
    onOpenRecords: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenPanel: () -> Unit,
    onOpenGachaLinks: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("工具箱", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            ToolCard(
                title = "角色面板计算",
                desc = "完整面板试算（不写入角色仓库）：任选角色，调整等级 / 星魂 / 行迹 / 光锥 / 遗器，实时计算完整面板并查看每项属性的来源明细。",
                onClick = onOpenPanel
            )
            ToolCard(
                title = "我的角色",
                desc = "角色仓库：录入、米游社导入并管理已拥有角色与配装，按游戏公式计算完整面板（等级 / 星魂 / 行迹 / 光锥 / 遗器），可保存多套配装。",
                onClick = onOpenRoster
            )
            ToolCard(
                title = "遗器",
                desc = "五星遗器库：按等级校验主副词条次数，录入、编辑遗器，穿脱给角色并查看套装效果。",
                onClick = onOpenRelicLib
            )
            ToolCard(
                title = "行动轴",
                desc = "编队、自动轴与手动排轴在同一页：按角色面板速度自动排轴，也可逐动选择普攻 / 战技 / 终结技，支持敌人配置、伤害报表、配速求解与各模式配速表。",
                onClick = onOpenAxis
            )
            ToolCard(
                title = "我见奇旅",
                desc = "按当期规则选出战池，逐幕安排 4 人队伍与精力，支持一键配队、幕间增益/备注、复制配队摘要与带到行动轴。",
                onClick = onOpenOdyssey
            )
            ToolCard(
                title = "攻略视频",
                desc = "按类型 / 模式 / 期数筛选攻略视频，也可只看我的编队角色；点卡片跳转 B 站播放。",
                onClick = onOpenVideos
            )
            ToolCard(
                title = "角色顶分",
                desc = "浏览 The Herta 角色顶分阵容快照，查看配装与命座，一键存入编队。",
                onClick = onOpenRecords
            )
            ToolCard(
                title = "抽卡分析",
                desc = "获取米家游戏（原神 / 绝区零 / 星铁）抽卡记录链接并直接分析：总抽数、出金率、小保底不歪率、每 UP 花费、各卡池五星历史；支持账号登录 / ADB / 云游戏 / 手动粘贴，也保留微信小程序兜底。",
                onClick = onOpenGachaLinks
            )
            ToolCard(
                title = "存档管理",
                desc = "把角色、遗器库、光锥库、编队与行动轴打包导出成 JSON 备份；换机或重装后一键导入恢复。",
                onClick = onOpenBackup
            )
        }
    }
}

@Composable
private fun ToolCard(title: String, desc: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(AppSurface, RoundedCornerShape(14.dp))
            .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(desc, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
    }
}
