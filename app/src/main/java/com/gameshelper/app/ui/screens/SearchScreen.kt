package com.gameshelper.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.SectionTitle
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.SearchHit
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiRepository
import com.gameshelper.app.wiki.WikiTypes

@Composable
fun SearchScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    onOpenHit: (SearchHit) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val hits = remember(repo, q) { if (q.isEmpty()) emptyList() else repo.search(q) }
    val grouped = remember(hits) { hits.groupBy { it.entityType } }
    val tips = remember(repo) {
        listOfNotNull(
            repo.listCharacters().firstOrNull()?.name,
            repo.listEquipment().firstOrNull()?.name,
            repo.listSets().firstOrNull()?.name,
            "行迹",
            "经验"
        )
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("搜索")
        Column(Modifier.padding(horizontal = 20.dp)) {
            SearchField(query, { query = it }, "搜索${meta.unitLabel}、${meta.equipLabel}、${meta.setLabel}、材料")
        }
        when {
            q.isEmpty() -> {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    SectionTitle("试试这些关键词")
                    Spacer(Modifier.height(8.dp))
                    FilterRow(tips, selected = "") { query = it }
                    Spacer(Modifier.height(26.dp))
                    Text(
                        "走索引表检索，支持名称、拼音首字母和全拼：如「卡夫卡」可搜「kfk」或「kafuka」，光锥、套装、材料同理；一次搜索全部条目类型。",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
            hits.isEmpty() -> EmptyList("没有找到与「$q」相关的内容")
            else -> {
                val order = listOf(
                    WikiTypes.CHARACTER, WikiTypes.EQUIPMENT, WikiTypes.SET, WikiTypes.MATERIAL, WikiTypes.GUIDE
                )
                LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp)) {
                    order.forEach { type ->
                        val list = grouped[type].orEmpty()
                        if (list.isNotEmpty()) {
                            item(key = "h-$type") {
                                SectionTitle(typeLabel(type, meta) + " · ${list.size}", Modifier.padding(top = 10.dp, bottom = 2.dp))
                            }
                            itemsIndexed(list, key = { _, h -> "$type-${h.entityId}" }) { i, hit ->
                                SearchHitRow(hit, typeLabel(type, meta), showDivider = i != list.lastIndex) { onOpenHit(hit) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun typeLabel(type: String, meta: WikiMeta): String = when (type) {
    WikiTypes.CHARACTER -> meta.unitLabel
    WikiTypes.EQUIPMENT -> meta.equipLabel
    WikiTypes.SET -> meta.setLabel
    WikiTypes.MATERIAL -> "材料"
    else -> "攻略"
}

@Composable
private fun SearchHitRow(hit: SearchHit, kindLabel: String, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(hit.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hit.extra.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(hit.extra, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.size(8.dp))
            Text(kindLabel, color = TextSecondary, fontSize = 11.sp)
            Spacer(Modifier.size(4.dp))
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
        }
        if (showDivider) Hairline()
    }
}
