package com.gameshelper.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.data.HomeToolsStore
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.AlertDialog
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.SoftIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Navy
import com.gameshelper.app.ui.theme.NavyMuted
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiFeatures
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiTypes
import com.gameshelper.app.ui.components.pagePadding

@Composable
fun HomeScreen(
    meta: WikiMeta,
    overlayRunning: Boolean,
    onToggleOverlay: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenTool: (String) -> Unit,
    onOpenTools: () -> Unit,
    onOpenPacks: () -> Unit,
    homeToolIds: List<String> = com.gameshelper.app.data.HomeToolsStore.DEFAULT,
    onSaveHomeTools: (List<String>) -> Unit = {}
) {
    val spec = com.gameshelper.app.data.GameSpec.resolve(meta)
    val catalog = com.gameshelper.app.data.homeToolCatalogFor(spec)
    var showCustomize by remember { mutableStateOf(false) }
    val homeTools = homeToolIds.mapNotNull { id -> catalog.firstOrNull { it.id == id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = pagePadding(), end = pagePadding(), top = 10.dp, bottom = 32.dp)
    ) {
        item { BrandBar(meta, onOpenPacks) }
        item { Spacer(Modifier.height(4.dp)) }
        item { HeroCard(onOpenSearch, onOpenTools) }
        if (spec.dataMode == com.gameshelper.app.data.GameSpec.DataMode.HsrTables) {
            item { Spacer(Modifier.height(10.dp)) }
            item { OverlayStrip(overlayRunning, onToggleOverlay) }
        }

        item { Spacer(Modifier.height(24.dp)) }
        item { SectionHead("资料目录", "DATABASE") }
        item { Spacer(Modifier.height(10.dp)) }
        item { CategoryGrid(meta, onOpenCategory) }

        item { Spacer(Modifier.height(24.dp)) }
        item {
            SectionHead(
                "实用工具",
                "WORKSPACE",
                action = "全部工具",
                onAction = onOpenTools,
                onCustomize = { showCustomize = true }
            )
        }
        item { Spacer(Modifier.height(10.dp)) }
        if (homeTools.isEmpty()) {
            item {
                EditorialCard(radius = 15.dp) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 15.dp)) {
                        Text("还没有选择首页工具", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Text("点击右上角「自定义」，勾选想显示的工具。", color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
            }
        } else {
            item { FeatureToolCard(homeTools.first()) { onOpenTool(homeTools.first().id) } }
            val rest = homeTools.drop(1)
            if (rest.isNotEmpty()) {
                item { Spacer(Modifier.height(9.dp)) }
                item {
                    EditorialCard(radius = 15.dp) {
                        Column(Modifier.padding(horizontal = 13.dp)) {
                            rest.forEachIndexed { index, spec ->
                                if (index > 0) Hairline()
                                ToolListRow(spec.icon, spec.title, spec.desc) { onOpenTool(spec.id) }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
        item { SectionHead("数据包", "DATA PACK") }
        item { Spacer(Modifier.height(10.dp)) }
        item { DataPackCard(meta, onOpenPacks) }

        item { Spacer(Modifier.height(10.dp)) }
        item {
            Text(
                "仅保存结构化文本与图标用于离线速查；原文、图片与版权归原作者及米游社、BWIKI 所有，详情页可跳转原页面。",
                color = Dim,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }

    if (showCustomize) {
        HomeToolsDialog(
            catalog = catalog,
            selectedIds = homeToolIds,
            onDismiss = { showCustomize = false },
            onSave = { ids ->
                showCustomize = false
                onSaveHomeTools(ids)
            }
        )
    }
}

@Composable
private fun HomeToolsDialog(
    catalog: List<HomeToolSpec>,
    selectedIds: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    var selected by remember { mutableStateOf(selectedIds.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("自定义首页工具", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "勾选要在首页「实用工具」显示的工具，按列表顺序展示，最靠前的一项作为主卡片。",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                Spacer(Modifier.height(6.dp))
                HomeToolCatalog.forEach { spec ->
                    if (spec.id !in catalog.map { it.id }) return@forEach
                    val checked = spec.id in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selected = if (checked) selected - spec.id else selected + spec.id }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (checked) Accent else Color.Transparent)
                                .border(1.5.dp, if (checked) Accent else AppBorder, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (checked) {
                                Icon(AppIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        SoftIcon(spec.icon, size = 28.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(spec.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                spec.desc,
                                color = TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(catalog.map { it.id }.filter { it in selected })
            }) {
                Text("保存", color = Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun BrandBar(meta: WikiMeta, onOpenPacks: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = buildAnnotatedString {
                append("Game")
                withStyle(SpanStyle(color = Accent)) { append("WIKIS") }
            },
            color = TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenPacks)
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                editionOf(meta),
                color = Dim,
                fontSize = 10.sp,
                letterSpacing = 0.7.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Icon(AppIcons.Chevron, contentDescription = "切换数据包", tint = Dim, modifier = Modifier.size(14.dp))
        }
    }
}

private fun editionOf(meta: WikiMeta): String =
    (if (meta.gameId == "hsr") "STAR RAIL" else meta.gameName) + " · DATABASE"

@Composable
private fun HeroCard(onOpenSearch: () -> Unit, onOpenTools: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(18.dp))
    ) {
        // 右上角极轻的圆环纹理，只作背景，不干扰文字
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width - 42.dp.toPx(), -4.dp.toPx())
            drawCircle(Color(0xFFF8FAF8), radius = 80.dp.toPx(), center = center)
            drawCircle(Color(0xFFFBFCFA), radius = 104.dp.toPx(), center = center)
            drawCircle(Color(0xFFE3EEE9), radius = 66.dp.toPx(), center = center, style = Stroke(width = 1.dp.toPx()))
        }
        Column(Modifier.padding(start = 17.dp, end = 17.dp, top = 17.dp, bottom = 16.dp)) {
            Text(
                "YOUR GAME COMPANION",
                color = Accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Spacer(Modifier.height(9.dp))
            Text(
                "需要的资料，\n一搜就有。",
                color = TextPrimary,
                fontSize = 26.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.9).sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "角色、光锥、遗器与培养工具。把复杂信息整理得简单一点。",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 20.sp,
                modifier = Modifier.widthIn(max = 250.dp)
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(Accent)
                        .clickable(onClick = onOpenSearch)
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("开始搜索", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    Icon(AppIcons.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    "浏览工具箱 →",
                    color = Accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenTools)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun OverlayStrip(running: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SoftIcon(AppIcons.Chest, size = 30.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("悬浮速查", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (running) "悬浮窗运行中，可在游戏画面上直接查询" else "在游戏画面上随时查询，不必切出游戏",
                color = TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (running) "关闭" else "开启",
            color = if (running) TextSecondary else Accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(if (running) AppSurfaceHi else AccentSoft)
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun SectionHead(
    title: String,
    tag: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    onCustomize: (() -> Unit)? = null
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(
            title,
            color = TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.25).sp,
            modifier = Modifier.weight(1f)
        )
        if (onCustomize != null) {
            Text(
                "自定义",
                color = Accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onCustomize)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
        if (action != null && onAction != null) {
            Text(
                action,
                color = Accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        } else {
            Text(tag, color = Dim, fontSize = 9.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private data class CategorySpec(
    val type: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String
)

/** 图鉴类型 → 首页资料目录图标（未知类型回退书签）。 */
private fun codexTypeIcon(type: String): ImageVector = when (type) {
    "operator", "character" -> AppIcons.Char
    "weapon", "lightcone", "equipment" -> AppIcons.LightCone
    "gear", "set", "relic" -> AppIcons.Relic
    "item", "material" -> AppIcons.Material
    "enemy" -> AppIcons.Build
    "pool" -> AppIcons.Chest
    "dungeon", "guide" -> AppIcons.Quest
    else -> AppIcons.Guide
}

@Composable
private fun CategoryGrid(meta: WikiMeta, onOpenCategory: (String) -> Unit) {
    val items = if (meta.isCodexPack) {
        // 通用图鉴包：资料目录由包内 entry_types 驱动，App 不硬编码任何游戏概念
        meta.entryTypes.map { t ->
            CategorySpec(t.type, codexTypeIcon(t.type), t.label, "离线速查 · ${t.count} 条")
        }
    } else buildList {
        add(CategorySpec(WikiTypes.CHARACTER, AppIcons.Char, meta.unitLabel, "档案与培养 · ${meta.countCharacters} 位"))
        add(CategorySpec(WikiTypes.EQUIPMENT, AppIcons.LightCone, meta.equipLabel, "效果与适配 · ${meta.countEquipment} 件"))
        add(CategorySpec(WikiTypes.SET, AppIcons.Relic, meta.setLabel, "套装与词条 · ${meta.countSets} 套"))
        add(CategorySpec(WikiTypes.MATERIAL, AppIcons.Material, "材料", "养成素材 · ${meta.countMaterials} 项"))
        if (WikiFeatures.SHOW_GUIDES) {
            add(CategorySpec(WikiTypes.GUIDE, AppIcons.Guide, "攻略", "攻略索引 · ${meta.countGuides} 篇"))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        items.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { spec ->
                    CategoryCard(spec, Modifier.weight(1f)) { onOpenCategory(spec.type) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CategoryCard(spec: CategorySpec, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SoftIcon(spec.icon, size = 34.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(spec.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(1.dp))
            Text(spec.subtitle, color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FeatureToolCard(spec: HomeToolSpec, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Navy)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Canvas(Modifier.matchParentSize()) {
            // 右上角淡色四角星装饰（画布绘制，不参与布局，不会撑高卡片）
            val cx = size.width - 34.dp.toPx()
            val cy = 6.dp.toPx()
            val outer = 42.dp.toPx()
            val inner = 9.dp.toPx()
            val p = androidx.compose.ui.graphics.Path()
            for (i in 0 until 8) {
                val ang = Math.toRadians((i * 45 - 90).toDouble())
                val rad = if (i % 2 == 0) outer else inner
                val x = cx + (rad * kotlin.math.cos(ang)).toFloat()
                val y = cy + (rad * kotlin.math.sin(ang)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, color = Color(0x14FFFFFF))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(39.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .border(1.dp, Color(0x3DFFFFFF), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(spec.icon, contentDescription = null, tint = Color(0xFFD9E8DF), modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(spec.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(spec.desc, color = NavyMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("→", color = Color(0xFFD6E5DF), fontSize = 18.sp)
        }
    }
}

@Composable
private fun ToolListRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(29.dp).clip(RoundedCornerShape(9.dp)).background(AppSurfaceHi),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(sub, color = TextSecondary, fontSize = 10.sp)
        }
        Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun DataPackCard(meta: WikiMeta, onOpenPacks: () -> Unit) {
    EditorialCard(radius = 15.dp) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${meta.gameName} · 数据包 v${meta.packVersion}",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "整理于 ${meta.builtAt.take(16)} · 来源 ${meta.source}",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "切换",
                color = Accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(AccentSoft)
                    .clickable(onClick = onOpenPacks)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}
