package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.components.CharacterRow
import com.gameshelper.app.ui.components.EquipmentRow
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.GuideRow
import com.gameshelper.app.ui.components.MaterialRow
import com.gameshelper.app.ui.components.EmptyStateCard
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.SetRow
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiRepository

private const val ALL = "全部"

private fun rarityFromTab(tab: String): Int? = tab.takeIf { it != ALL }?.removeSuffix("星")?.toIntOrNull()

@Composable
fun CharactersScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    onBack: () -> Unit,
    onOpen: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var rarity by remember { mutableStateOf(ALL) }
    var path by remember { mutableStateOf(ALL) }
    var element by remember { mutableStateOf(ALL) }
    val paths = remember(repo) { listOf(ALL) + repo.characterPaths() }
    val elements = remember(repo) { listOf(ALL) + repo.characterElements() }
    val list = remember(repo, query, rarity, path, element) {
        repo.listCharacters(
            rarity = rarityFromTab(rarity),
            path = path.takeIf { it != ALL },
            element = element.takeIf { it != ALL },
            query = query
        )
    }
    val pad = pagePadding()
    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar(meta.unitLabel, onBack = onBack) {
            Text("${list.size} 位", color = TextSecondary, fontSize = 13.sp)
        }
        Column(Modifier.padding(horizontal = pad)) {
            PageHeading("CHARACTERS", meta.unitLabel, "按稀有度、命途与属性筛选，支持拼音首字母搜索。")
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, "搜索角色名、首字母或拼音（如 kfk / kafuka）")
            Spacer(Modifier.height(6.dp))
            LabeledFilterRow("稀有", listOf(ALL, "5星", "4星"), rarity) { rarity = it }
            LabeledFilterRow("命途", paths, path) { path = it }
            LabeledFilterRow("属性", elements, element) { element = it }
        }
        if (list.isEmpty()) EmptyList("没有符合条件的${meta.unitLabel}") else {
            LazyColumn(contentPadding = PaddingValues(start = pad, end = pad, top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(list, key = { _, c -> c.id }) { i, c ->
                    CharacterRow(c, showDivider = i != list.lastIndex) { onOpen(c.id) }
                }
            }
        }
    }
}

@Composable
fun EquipmentScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    onBack: () -> Unit,
    onOpen: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var rarity by remember { mutableStateOf(ALL) }
    var path by remember { mutableStateOf(ALL) }
    val paths = remember(repo) { listOf(ALL) + repo.equipmentPaths() }
    val list = remember(repo, query, rarity, path) {
        repo.listEquipment(
            rarity = rarityFromTab(rarity),
            path = path.takeIf { it != ALL },
            query = query
        )
    }
    val pad = pagePadding()
    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar(meta.equipLabel, onBack = onBack) {
            Text("${list.size} 件", color = TextSecondary, fontSize = 13.sp)
        }
        Column(Modifier.padding(horizontal = pad)) {
            PageHeading("LIGHTCONES", meta.equipLabel, "查看光锥属性、技能与适配说明。")
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, "搜索${meta.equipLabel}名、首字母或拼音（如 dyz / dangyizhe）")
            Spacer(Modifier.height(6.dp))
            LabeledFilterRow("稀有", listOf(ALL, "5星", "4星", "3星"), rarity) { rarity = it }
            LabeledFilterRow("命途", paths, path) { path = it }
        }
        if (list.isEmpty()) EmptyList("没有符合条件的${meta.equipLabel}") else {
            LazyColumn(contentPadding = PaddingValues(start = pad, end = pad, top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                    EquipmentRow(e, showDivider = i != list.lastIndex) { onOpen(e.id) }
                }
            }
        }
    }
}

@Composable
fun SetsScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    onBack: () -> Unit,
    onOpen: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ALL) }
    val tabs = remember(repo) { listOf(ALL) + repo.setCategories() }
    val list = remember(repo, query, filter) {
        repo.listSets(
            category = filter.takeIf { it != ALL },
            query = query
        )
    }
    val pad = pagePadding()
    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar(meta.setLabel, onBack = onBack) {
            Text("${list.size} 套", color = TextSecondary, fontSize = 13.sp)
        }
        Column(Modifier.padding(horizontal = pad)) {
            PageHeading("RELICS", meta.setLabel, "查看套装效果与套装内单件。")
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, "搜索套装名、首字母或拼音、效果关键词")
            Spacer(Modifier.height(6.dp))
            LabeledFilterRow("类别", tabs, filter) { filter = it }
        }
        if (list.isEmpty()) EmptyList("没有符合条件的${meta.setLabel}") else {
            LazyColumn(contentPadding = PaddingValues(start = pad, end = pad, top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
                    SetRow(s, showDivider = i != list.lastIndex) { onOpen(s.id) }
                }
            }
        }
    }
}

@Composable
fun MaterialsScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    onBack: () -> Unit,
    onOpen: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ALL) }
    var rarity by remember { mutableStateOf(ALL) }
    val tabs = remember(repo) { listOf(ALL) + repo.materialTypes() }
    val rarityTabs = remember(repo) { listOf(ALL) + repo.materialRarities().map { "${it}星" } }
    val list = remember(repo, query, filter, rarity) {
        repo.listMaterials(
            matType = filter.takeIf { it != ALL },
            rarity = rarityFromTab(rarity),
            query = query
        )
    }
    val pad = pagePadding()
    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar("材料", onBack = onBack) {
            Text("${list.size} 项", color = TextSecondary, fontSize = 13.sp)
        }
        Column(Modifier.padding(horizontal = pad)) {
            PageHeading("MATERIALS", "材料", "升级、晋阶与行迹所需材料速查。")
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, "搜索材料名、首字母或拼音、类型、用途")
            Spacer(Modifier.height(6.dp))
            LabeledFilterRow("类型", tabs, filter) { filter = it }
            LabeledFilterRow("稀有", rarityTabs, rarity) { rarity = it }
        }
        if (list.isEmpty()) EmptyList("没有符合条件的材料") else {
            LazyColumn(contentPadding = PaddingValues(start = pad, end = pad, top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(list, key = { _, m -> m.id }) { i, m ->
                    MaterialRow(m, showDivider = i != list.lastIndex) { onOpen(m.id) }
                }
            }
        }
    }
}

@Composable
fun GuidesScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val list = remember(repo, query) { repo.listGuides(query) }
    val pad = pagePadding()
    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar("攻略", onBack = onBack) {
            Text("${list.size} 篇", color = TextSecondary, fontSize = 13.sp)
        }
        Column(Modifier.padding(horizontal = pad)) {
            PageHeading("GUIDES", "攻略", "按角色查看培养攻略与相关链接。")
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, "搜索角色攻略（名称 / 首字母 / 拼音）")
        }
        if (list.isEmpty()) EmptyList("没有符合条件的攻略") else {
            LazyColumn(contentPadding = PaddingValues(start = pad, end = pad, top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(list, key = { _, g -> g.id }) { i, g ->
                    GuideRow(g, showDivider = i != list.lastIndex) { onOpenUrl(g.url) }
                }
            }
        }
    }
}

/** 带左侧小标签的筛选行：多行之间可叠加生效。 */
@Composable
internal fun LabeledFilterRow(label: String, tabs: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(32.dp))
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                FilterTab(tab, selected = selected == tab, onClick = { onSelect(tab) })
            }
        }
    }
}

@Composable
internal fun FilterRow(tabs: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        tabs.forEach { tab ->
            FilterTab(tab, selected = selected == tab, onClick = { onSelect(tab) })
        }
    }
}

@Composable
internal fun EmptyList(text: String) {
    Column(
        modifier = Modifier.fillMaxSize().pagePadding().padding(top = 16.dp)
    ) {
        EmptyStateCard(title = text, hint = "试试换个关键词，或清空筛选条件。")
    }
}
