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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.SectionTitle
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiFeatures
import com.gameshelper.app.wiki.WikiMeta

@Composable
fun HomeScreen(
    meta: WikiMeta,
    overlayRunning: Boolean,
    onToggleOverlay: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCharacters: () -> Unit,
    onOpenEquipment: () -> Unit,
    onOpenSets: () -> Unit,
    onOpenMaterials: () -> Unit,
    onOpenGuides: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPacks: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp)
    ) {
        item { HomeHeader(meta, onOpenSettings, onOpenPacks) }

        item {
            Spacer(Modifier.height(20.dp))
            SearchEntry(onOpenSearch)
        }

        item {
            Spacer(Modifier.height(14.dp))
            OverlayActionRow(running = overlayRunning, onToggle = onToggleOverlay)
        }

        item {
            Spacer(Modifier.height(28.dp))
            SectionTitle("百科目录")
            Spacer(Modifier.height(4.dp))
            Column {
                CategoryRow(AppIcons.Char, meta.unitLabel, "${meta.countCharacters} 位", onOpenCharacters, showDivider = true)
                CategoryRow(AppIcons.Chest, meta.equipLabel, "${meta.countEquipment} 件", onOpenEquipment, showDivider = true)
                CategoryRow(AppIcons.Guide, meta.setLabel, "${meta.countSets} 套", onOpenSets, showDivider = true)
                CategoryRow(AppIcons.Quest, "材料", "${meta.countMaterials} 项", onOpenMaterials, showDivider = WikiFeatures.SHOW_GUIDES)
                if (WikiFeatures.SHOW_GUIDES) {
                    CategoryRow(AppIcons.Open, "攻略", "${meta.countGuides} 篇", onOpenGuides, showDivider = false)
                }
            }
        }

        item {
            Spacer(Modifier.height(26.dp))
            SectionTitle("工具")
            Spacer(Modifier.height(4.dp))
            Column {
                CategoryRow(AppIcons.Build, "工具箱", "角色 · 遗器 · 行动轴 · 抽卡分析", onOpenTools, showDivider = false)
            }
        }

        item {
            Spacer(Modifier.height(26.dp))
            Text(
                "数据来源：米游社 · 开拓者笔记（角色配装 / 星魂 / 图标）及 BWIKI · 崩坏：星穹铁道WIKI（基础图鉴）\n" +
                    "数据包版本 v${meta.packVersion} · 整理于 ${meta.builtAt.take(16)}",
                color = Dim,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "仅保存结构化文本与图标用于离线速查；原文、图片与版权归原作者及米游社、BWIKI 所有，详情页可跳转原页面。",
                color = Dim,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun HomeHeader(meta: WikiMeta, onOpenSettings: () -> Unit, onOpenPacks: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    meta.gameName,
                    color = TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AccentSoft)
                        .clickable(onClick = onOpenPacks)
                        .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("切换", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Icon(AppIcons.Chevron, contentDescription = "切换数据包", tint = Accent, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenPacks)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "数据包 v${meta.packVersion}",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.width(2.dp))
                Icon(AppIcons.Chevron, contentDescription = "管理数据包", tint = Dim, modifier = Modifier.size(14.dp))
            }
        }
        IconButton(onClick = onOpenSettings) {
            Icon(AppIcons.Tune, contentDescription = "设置", tint = TextSecondary)
        }
    }
}

@Composable
private fun SearchEntry(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AppSurfaceHi)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(AppIcons.Search, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("搜索角色、光锥、遗器、材料（支持首字母 / 全拼）", color = Dim, fontSize = 14.sp)
    }
}

@Composable
private fun OverlayActionRow(running: Boolean, onToggle: () -> Unit) {
    if (!running) {
        Button(
            onClick = onToggle,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
        ) {
            Icon(AppIcons.Chest, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("开启悬浮窗速查", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AppSurfaceHi)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(AppIcons.Chest, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("悬浮窗运行中", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                "关闭",
                color = Accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun CategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(16.dp))
            Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(subtitle, color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}
