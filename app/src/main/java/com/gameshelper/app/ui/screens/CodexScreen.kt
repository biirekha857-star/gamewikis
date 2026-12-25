package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.EntryTypeSpec
import com.gameshelper.app.wiki.WikiEntry
import com.gameshelper.app.wiki.WikiRepository

/**
 * 通用游戏图鉴（多游戏聚合）。
 * 数据完全由资源包声明（meta.entry_types + entries 表），App 端不硬编码任何游戏概念：
 * - 总览：entryTypes 网格入口（含分类速览）
 * - 列表：单类型条目网格（图标 + 名称 + 副标题），分类 tab + 搜索
 * - 详情：contentJson → sections（kv / rows / text）通用渲染
 */

/** 图鉴总览 + 内部导航（首页工具 / 工具箱 tab 用）。 */
@Composable
fun CodexScreen(
    repo: WikiRepository,
    types: List<EntryTypeSpec>,
    onBack: (() -> Unit)? = null
) {
    var selectedType by rememberSaveable { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<WikiEntry?>(null) }

    when {
        selectedEntry != null -> CodexDetail(entry = selectedEntry!!, onBack = { selectedEntry = null })
        selectedType.isNotBlank() -> {
            val t = types.firstOrNull { it.type == selectedType }
                ?: EntryTypeSpec(selectedType, selectedType, 0)
            CodexTypeScreen(repo, t, onBack = { selectedType = "" })
        }
        else -> CodexOverview(repo, types, onBack) { selectedType = it.type }
    }
}

/** 单类型列表页（资料目录 / 搜索「查看全部」直达），内部可进详情。 */
@Composable
fun CodexTypeScreen(repo: WikiRepository, type: EntryTypeSpec, onBack: () -> Unit) {
    var selectedEntry by remember { mutableStateOf<WikiEntry?>(null) }
    if (selectedEntry != null) {
        CodexDetail(entry = selectedEntry!!, onBack = { selectedEntry = null })
        return
    }
    var category by rememberSaveable(type.type) { mutableStateOf("") }
    var query by rememberSaveable(type.type) { mutableStateOf("") }
    val cats = remember(type.type) { runCatching { repo.entryCategories(type.type) }.getOrDefault(emptyList()) }
    val entries = remember(type.type, category, query) {
        runCatching { repo.listEntries(type.type, category, query) }.getOrDefault(emptyList())
    }

    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar(type.label, onBack = onBack)
        Column(Modifier.padding(horizontal = pagePadding())) {
            Spacer(Modifier.height(6.dp))
            SearchField(query, { query = it }, "搜索${type.label}名称 / 拼音…")
            if (cats.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    FilterTab("全部", selected = category.isBlank()) { category = "" }
                    cats.forEach { (c, n) ->
                        FilterTab("$c $n", selected = category == c) { category = c }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (entries.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = pagePadding(), vertical = 30.dp)) {
                Text("没有找到条目。换个关键词或分类试试。", color = TextSecondary, fontSize = 12.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 96.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = pagePadding(), end = pagePadding(), top = 6.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(entries, key = { it.type + ":" + it.id }) { e ->
                    CodexEntryCard(e, onClick = { selectedEntry = e })
                }
            }
        }
    }
}

@Composable
private fun CodexOverview(
    repo: WikiRepository,
    types: List<EntryTypeSpec>,
    onBack: (() -> Unit)?,
    onOpenType: (EntryTypeSpec) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = pagePadding(), end = pagePadding(), top = 12.dp, bottom = 32.dp)
    ) {
        if (onBack != null) {
            item(key = "top") { ScreenTopBar("游戏图鉴", onBack = onBack) }
            item { Spacer(Modifier.height(8.dp)) }
        }
        item(key = "heading") {
            PageHeading("GAME CODEX", "游戏图鉴", "干员、武器、物品、敌人与卡池的离线速查。")
            Spacer(Modifier.height(18.dp))
        }
        items(types.size, key = { "t$it" }) { i ->
            val t = types[i]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(15.dp))
                    .background(AppSurface)
                    .border(1.dp, AppBorder, RoundedCornerShape(15.dp))
                    .clickable { onOpenType(t) }
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(AccentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            t.label.take(1),
                            color = Accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${t.count} 条", color = TextSecondary, fontSize = 10.sp)
                    }
                    Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
                }
                val cats = remember(t.type) {
                    runCatching { repo.entryCategories(t.type).take(6) }.getOrDefault(emptyList())
                }
                if (cats.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        cats.joinToString(" · ") { it.first },
                        color = TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (i != types.lastIndex) Spacer(Modifier.height(9.dp))
        }
    }
}

@Composable
private fun CodexEntryCard(e: WikiEntry, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WikiIcon(
            path = e.icon,
            width = 52.dp,
            height = 52.dp,
            placeholderText = e.name,
            shape = RoundedCornerShape(10.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            e.name,
            color = TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (e.subtitle.isNotBlank() || e.category.isNotBlank()) {
            Text(
                e.subtitle.ifBlank { e.category },
                color = TextSecondary,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 条目详情（公开：搜索命中 / 图鉴导航共用）。 */
@Composable
fun CodexDetail(entry: WikiEntry, onBack: () -> Unit) {
    val sections = remember(entry.id, entry.type) { parseEntrySections(entry.contentJson) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item(key = "top") { ScreenTopBar(entry.name, onBack = onBack) }
        item(key = "hero") {
            Column(Modifier.padding(horizontal = pagePadding())) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WikiIcon(
                        path = entry.icon,
                        width = 64.dp,
                        height = 64.dp,
                        placeholderText = entry.name,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.name, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        if (entry.subtitle.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(entry.subtitle, color = TextSecondary, fontSize = 11.sp)
                        }
                        val meta = listOf(
                            entry.category,
                            if (entry.rarity > 0) "★".repeat(entry.rarity.coerceIn(1, 6)) else null
                        ).filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(meta, color = Accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (entry.summary.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(entry.summary, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(14.dp))
            }
        }
        items(sections.size, key = { "s$it" }) { i ->
            val sec = sections[i]
            Column(Modifier.padding(horizontal = pagePadding())) {
                if (sec.title.isNotBlank()) {
                    Text(
                        sec.title,
                        color = Accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(AppSurface)
                        .border(1.dp, AppBorder, RoundedCornerShape(13.dp))
                ) {
                    var first = true
                    sec.kv.forEach { (k, v) ->
                        if (!first) Hairline()
                        first = false
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(k, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(92.dp))
                            Text(v, color = TextPrimary, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
                        }
                    }
                    sec.rows.forEachIndexed { ri, row ->
                        if (!first || ri > 0) Hairline()
                        first = false
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)) {
                            row.forEachIndexed { j, cell ->
                                Text(
                                    cell,
                                    color = if (j == 0) TextPrimary else TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (j == 0) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    if (sec.kv.isEmpty() && sec.rows.isEmpty() && sec.text.isNotBlank()) {
                        Text(
                            sec.text,
                            color = TextPrimary,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Spacer(Modifier.height(13.dp))
            }
        }
        item(key = "src") {
            Text(
                "数据整理自 fz.wiki / yuanaruru，仅供离线速查；版权归原作者及原站所有。",
                color = Dim,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = pagePadding())
            )
        }
    }
}

data class CodexSection(val title: String, val kv: List<Pair<String, String>>, val rows: List<List<String>>, val text: String)

/** 极简解析：contentJson → sections（键值表 / 行表 / 纯文本），由包生成端保证结构。 */
private fun parseEntrySections(json: String): List<CodexSection> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val kv = ArrayList<Pair<String, String>>()
            val rows = ArrayList<List<String>>()
            o.optJSONObject("kv")?.let { kvObj ->
                val keys = kvObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    kv += k to kvObj.optString(k)
                }
            }
            o.optJSONArray("rows")?.let { rarr ->
                (0 until rarr.length()).forEach { ri ->
                    val cells = rarr.getJSONArray(ri)
                    rows += (0 until cells.length()).map { cells.optString(it) }
                }
            }
            CodexSection(
                title = o.optString("title"),
                kv = kv,
                rows = rows,
                text = o.optString("text")
            )
        }
    }.getOrDefault(emptyList())
}
