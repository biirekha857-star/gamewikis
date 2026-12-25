package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.SoftIcon
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.SearchHit
import com.gameshelper.app.wiki.WikiFeatures
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiRepository
import com.gameshelper.app.wiki.WikiTypes
import com.gameshelper.app.ui.components.pagePadding

/** 搜索页「全部」分类的取值。 */
const val SEARCH_CATEGORY_ALL = "all"

@Composable
fun SearchScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    category: String,
    onCategoryChange: (String) -> Unit,
    onOpenHit: (SearchHit) -> Unit,
    onOpenList: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val cat = if (category.isBlank()) SEARCH_CATEGORY_ALL else category

    val filters = if (meta.isCodexPack) {
        buildList {
            add(SEARCH_CATEGORY_ALL to "全部")
            meta.entryTypes.forEach { add(it.type to it.label) }
        }
    } else buildList {
        add(SEARCH_CATEGORY_ALL to "全部")
        add(WikiTypes.CHARACTER to meta.unitLabel)
        add(WikiTypes.EQUIPMENT to meta.equipLabel)
        add(WikiTypes.SET to meta.setLabel)
        add(WikiTypes.MATERIAL to "材料")
        if (WikiFeatures.SHOW_GUIDES) add(WikiTypes.GUIDE to "攻略")
    }

    val hits = remember(repo, q) { if (q.isEmpty()) emptyList() else repo.search(q) }
    val categoryHits = remember(repo, cat) {
        if (cat == SEARCH_CATEGORY_ALL) emptyList()
        else runCatching { fullCategoryHits(repo, cat) }.getOrDefault(emptyList())
    }
    val rows = when {
        q.isNotEmpty() -> hits.filter { cat == SEARCH_CATEGORY_ALL || it.entityType == cat }
        cat != SEARCH_CATEGORY_ALL -> categoryHits
        else -> emptyList()
    }
    // 条目 id → 图标路径（与图鉴列表同一套图标）
    val iconMap = remember(repo, meta.isCodexPack) {
        buildMap {
            if (meta.isCodexPack) {
                meta.entryTypes.forEach { t ->
                    runCatching { repo.listEntries(t.type) }.getOrDefault(emptyList()).forEach { e ->
                        put("${t.type}:${e.id}", e.icon)
                    }
                }
            } else {
                runCatching { repo.listCharacters() }.getOrDefault(emptyList()).forEach { put("${WikiTypes.CHARACTER}:${it.id}", it.icon) }
                runCatching { repo.listEquipment() }.getOrDefault(emptyList()).forEach { put("${WikiTypes.EQUIPMENT}:${it.id}", it.icon) }
                runCatching { repo.listSets() }.getOrDefault(emptyList()).forEach { put("${WikiTypes.SET}:${it.id}", it.icon) }
                runCatching { repo.listMaterials() }.getOrDefault(emptyList()).forEach { put("${WikiTypes.MATERIAL}:${it.id}", it.icon) }
            }
        }
    }
    val tips = remember(repo, meta.isCodexPack) {
        if (meta.isCodexPack) {
            meta.entryTypes.take(3).mapNotNull { t ->
                runCatching { repo.listEntries(t.type) }.getOrDefault(emptyList()).firstOrNull()?.name
            }
        } else listOfNotNull(
            repo.listCharacters().firstOrNull()?.name,
            repo.listEquipment().firstOrNull()?.name,
            repo.listSets().firstOrNull()?.name,
            "行迹",
            "经验"
        )
    }

    Column(Modifier.fillMaxSize().background(AppBg).imePadding()) {
        Column(Modifier.pagePadding()) {
            Spacer(Modifier.height(14.dp))
            PageHeading("EXPLORE DATABASE", "搜索资料", "支持名称、拼音首字母与分类筛选。")
            Spacer(Modifier.height(16.dp))
            SearchField(query, { query = it }, "搜索${meta.unitLabel}、${meta.equipLabel}、${meta.setLabel}、材料…")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                filters.forEach { (value, label) ->
                    FilterTab(label, selected = cat == value, onClick = { onCategoryChange(value) })
                }
            }
        }

        when {
            q.isEmpty() && cat == SEARCH_CATEGORY_ALL -> {
                Column(Modifier.pagePadding()) {
                    Text(
                        "推荐查找",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(top = 13.dp, bottom = 8.dp)
                    )
                    FilterRow(tips, selected = "") { query = it }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        "走索引表检索，支持名称、拼音首字母和全拼：如「卡夫卡」可搜「kfk」或「kafuka」，光锥、套装、材料同理；一次搜索全部条目类型。",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
            rows.isEmpty() -> {
                Box(Modifier.fillMaxWidth().pagePadding().padding( vertical = 26.dp)) {
                    Text(
                        if (q.isNotEmpty()) "没有找到与「$q」相关的内容。\n试试更短的关键词，或切换分类。"
                        else "该分类暂无内容。",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = pagePadding(), end = pagePadding(), top = 4.dp, bottom = 24.dp)
                ) {
                    item(key = "meta") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (q.isNotEmpty()) "${rows.size} 条结果"
                                else "${rows.size} 条 · ${typeLabel(cat, meta)}",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (q.isEmpty() && cat != SEARCH_CATEGORY_ALL) {
                                Text(
                                    "按稀有度 / 命途筛选 →",
                                    color = Accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onOpenList(cat) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    itemsIndexed(rows, key = { i, h -> "${h.entityType}-${h.entityId}-$i" }) { i, hit ->
                        SearchHitRow(
                            hit, meta,
                            iconPath = iconMap["${hit.entityType}:${hit.entityId}"].orEmpty(),
                            showDivider = i != rows.lastIndex
                        ) { onOpenHit(hit) }
                    }
                }
            }
        }
    }
}

private fun fullCategoryHits(repo: WikiRepository, type: String): List<SearchHit> {
    // 图鉴包类型在调用处已按 meta 解析；这里按 repo 能力兜底
    return when (type) {
        WikiTypes.CHARACTER -> repo.listCharacters().map { c ->
            SearchHit(
                WikiTypes.CHARACTER,
                c.id,
                c.name,
                listOf(c.path, c.element).filter { it.isNotBlank() }.joinToString(" · ")
            )
        }
        WikiTypes.EQUIPMENT -> repo.listEquipment().map { e ->
            SearchHit(
                WikiTypes.EQUIPMENT,
                e.id,
                e.name,
                e.path.ifBlank { "" }
            )
        }
        WikiTypes.SET -> repo.listSets().map { s ->
            SearchHit(WikiTypes.SET, s.id, s.name, s.category.ifBlank { "套装" })
        }
        WikiTypes.MATERIAL -> repo.listMaterials().map { m ->
            SearchHit(WikiTypes.MATERIAL, m.id, m.name, m.matType.ifBlank { "材料" })
        }
        WikiTypes.GUIDE -> repo.listGuides().map { g ->
            SearchHit(WikiTypes.GUIDE, g.id, g.title.ifBlank { g.name }, g.source)
        }
        else -> repo.listEntries(type).map { e ->
            SearchHit(e.type, e.id, e.name, e.subtitle.ifBlank { e.category })
        }
    }
}

private fun typeLabel(type: String, meta: WikiMeta): String {
    if (meta.isCodexPack) {
        return meta.entryTypes.firstOrNull { it.type == type }?.label ?: "条目"
    }
    return when (type) {
        WikiTypes.CHARACTER -> meta.unitLabel
        WikiTypes.EQUIPMENT -> meta.equipLabel
        WikiTypes.SET -> meta.setLabel
        WikiTypes.MATERIAL -> "材料"
        else -> "攻略"
    }
}

private fun iconFor(type: String, meta: WikiMeta): ImageVector {
    if (meta.isCodexPack) return AppIcons.Guide
    return when (type) {
        WikiTypes.CHARACTER -> AppIcons.Char
        WikiTypes.EQUIPMENT -> AppIcons.LightCone
        WikiTypes.SET -> AppIcons.Relic
        WikiTypes.MATERIAL -> AppIcons.Material
        else -> AppIcons.Guide
    }
}

@Composable
private fun SearchHitRow(hit: SearchHit, meta: WikiMeta, iconPath: String, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                iconPath.isNotBlank() && hit.entityType == WikiTypes.CHARACTER -> WikiIcon(
                    path = iconPath, width = 42.dp, height = 42.dp,
                    placeholderText = hit.name, shape = RoundedCornerShape(10.dp), contentDescription = hit.name
                )
                iconPath.isNotBlank() && hit.entityType == WikiTypes.EQUIPMENT -> WikiIcon(
                    path = iconPath, width = 36.dp, height = 48.dp,
                    placeholderText = hit.name, shape = RoundedCornerShape(6.dp), fit = true, contentDescription = hit.name
                )
                iconPath.isNotBlank() && hit.entityType == WikiTypes.SET -> WikiIcon(
                    path = iconPath, width = 36.dp, height = 36.dp,
                    placeholderText = hit.name, shape = RoundedCornerShape(8.dp), fit = true, contentDescription = hit.name
                )
                iconPath.isNotBlank() && hit.entityType == WikiTypes.MATERIAL -> WikiIcon(
                    path = iconPath, width = 34.dp, height = 34.dp,
                    placeholderText = hit.name, shape = RoundedCornerShape(8.dp), fit = true, contentDescription = hit.name
                )
                else -> SoftIcon(iconFor(hit.entityType, meta), size = 36.dp)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    hit.name,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = listOf(typeLabel(hit.entityType, meta), hit.extra)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (sub.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(sub, color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}
