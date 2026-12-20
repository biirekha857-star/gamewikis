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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.gameshelper.app.ui.components.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.OwnedLightcone
import com.gameshelper.app.hsr.OwnedRelic
import com.gameshelper.app.hsr.RosterLightcone
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.defaultPromotion
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun HsrReady2(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            HsrData.ensure(ctx)
            com.gameshelper.app.hsr.EnemyDb.ensure(ctx)
            com.gameshelper.app.hsr.HsrCommunityData.ensure(ctx)
        }
        ready = true
    }
    if (ready) content() else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
    }
}

// ==================== 遗器库 ====================

@Composable
fun RelicLibraryScreen(store: RosterStore, onBack: () -> Unit) {
    HsrReady2 {
        var ver by remember { mutableStateOf(0) }
        var slotPicker by remember { mutableStateOf(false) }
        var newSlot by remember { mutableStateOf<String?>(null) }
        var editOwned by remember { mutableStateOf<OwnedRelic?>(null) }
        var equipTarget by remember { mutableStateOf<OwnedRelic?>(null) }
        var deleteTarget by remember { mutableStateOf<OwnedRelic?>(null) }
        var query by remember { mutableStateOf("") }
        var slotFilter by remember { mutableStateOf<String?>(null) }
        val relics = remember(ver) { store.relics.toList() }
        val filteredRelics = remember(relics, query, slotFilter) {
            val q = query.trim()
            relics.filter { o ->
                val p = HsrData.piece(o.relic.pieceId)
                (slotFilter == null || p?.slot == slotFilter) &&
                    (q.isEmpty() || (p?.name ?: "").contains(q) || (HsrData.relicSet(p?.setId ?: "")?.name ?: "").contains(q))
            }
        }

        Column(Modifier.fillMaxSize()) {
            ScreenTopBar("遗器", onBack = onBack, trailing = {
                TextButton(onClick = { slotPicker = true }) {
                    Text("添加遗器", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            })
            if (relics.isNotEmpty()) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索遗器名 / 套装名")
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val chips = listOf<String?>(null) + HsrStats.SLOT_ORDER
                        for (sf in chips) {
                            val sel = sf == slotFilter
                            Text(
                                if (sf == null) "全部" else HsrStats.SLOT_NAMES[sf] ?: sf,
                                color = if (sel) Color.White else TextPrimary, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) Accent else AppSurfaceHi)
                                    .clickable { slotFilter = sf }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
            if (relics.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("遗器库是空的", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "点右上角「添加遗器」，按部位录入你已有的五星遗器，\n系统会按等级校验主副词条次数，并可穿到角色身上。",
                        color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
                ) {
                    if (filteredRelics.isEmpty()) item { Text("没有符合条件的遗器", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp)) }
                    items(filteredRelics, key = { it.uid }) { owned ->
                        owned.rowContent(store) { editOwned = owned }
                        // 操作行
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                            val eq = owned.equippedBy
                            Text(
                                if (eq == null) "穿戴" else "卸下",
                                color = Accent, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        if (eq == null) equipTarget = owned else {
                                            store.unequipRelic(owned); ver++
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Text(
                                "删除", color = Danger, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { deleteTarget = owned }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(AppBorder))
                    }
                }
            }
        }

        // 部位选择
        if (slotPicker) {
            AlertDialog(
                onDismissRequest = { slotPicker = false },
                title = { Text("选择遗器部位") },
                text = {
                    Column {
                        for (slot in HsrStats.SLOT_ORDER) {
                            Text(
                                HsrStats.SLOT_NAMES[slot] ?: slot,
                                color = TextPrimary, fontSize = 14.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { slotPicker = false; newSlot = slot }
                                    .padding(vertical = 10.dp, horizontal = 6.dp)
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { slotPicker = false }) { Text("取消", color = TextSecondary) } }
            )
        }
        newSlot?.let { slot ->
            RelicSlotDialog(
                slot = slot,
                current = null,
                onDismiss = { newSlot = null },
                onSave = { r ->
                    if (r != null) { store.addOwnedRelic(r); ver++ }
                    newSlot = null
                }
            )
        }
        editOwned?.let { owned ->
            val slot = HsrData.piece(owned.relic.pieceId)?.slot ?: "HEAD"
            RelicSlotDialog(
                slot = slot,
                current = owned.relic,
                onDismiss = { editOwned = null },
                onSave = { r ->
                    if (r == null) {
                        if (owned.equippedBy != null) store.unequipRelic(owned)
                    } else {
                        store.updateOwnedRelic(owned, r)
                    }
                    editOwned = null; ver++
                }
            )
        }
        equipTarget?.let { owned ->
            CharacterPickForEquip(store, onDismiss = { equipTarget = null }) { charId ->
                store.equipRelic(charId, owned)
                equipTarget = null; ver++
            }
        }
        deleteTarget?.let { owned ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text("删除遗器") },
                text = { Text("从遗器库删除这件遗器？" + if (owned.equippedBy != null) "（会同时从角色身上卸下）" else "") },
                confirmButton = {
                    TextButton(onClick = { store.deleteOwnedRelic(owned); deleteTarget = null; ver++ }) { Text("删除", color = Danger) }
                },
                dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消", color = TextSecondary) } }
            )
        }
    }
}

@Composable
private fun OwnedRelic.rowContent(store: RosterStore, onClick: () -> Unit) {
    val piece = HsrData.piece(relic.pieceId)
    val setName = piece?.let { HsrData.relicSet(it.setId)?.name ?: "套装 ${it.setId}" } ?: "未知套装"
    val slotName = piece?.let { HsrStats.SLOT_NAMES[it.slot] ?: it.slot } ?: ""
    val main = piece?.let { HsrData.mainAffixes[it.mainGroup]?.get(relic.mainAffix) }
    val eqName = equippedBy?.let { HsrData.character(it)?.name ?: it }
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(top = 12.dp, bottom = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            WikiIcon(
                path = HsrData.relicPieceIconPath(piece),
                width = 44.dp, height = 44.dp,
                placeholderText = slotName.take(1),
                shape = RoundedCornerShape(9.dp),
                fit = true
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$setName·$slotName", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("+${relic.level}", color = TextSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        if (main != null) {
                            append(HsrStats.typeLabel(main.type)).append(" ").append(HsrStats.formatAffixValue(main.type, main.base + main.step * relic.level))
                        }
                        if (relic.subAffixes.isNotEmpty()) {
                            append("  |  ")
                            append(relic.subAffixes.joinToString(" ") { s ->
                                val d = piece?.let { HsrData.subAffixes[it.subGroup]?.get(s.affix) }
                                if (d != null) HsrStats.typeLabel(d.type) + "+" + s.count else "?"
                            })
                        }
                    },
                    color = TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (eqName != null) "穿戴中：$eqName" else "未穿戴",
                    color = if (eqName != null) Accent else Dim, fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun CharacterPickForEquip(store: RosterStore, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val chars = remember { store.characters.values.sortedBy { HsrData.character(it.id)?.releaseOrder ?: 0 } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择角色") },
        text = {
            if (chars.isEmpty()) {
                Text("角色仓库里还没有角色，先到「角色」里添加。", color = TextSecondary, fontSize = 13.sp)
            } else {
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                    for (c in chars) {
                        val ch = HsrData.character(c.id) ?: continue
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(c.id) }.padding(vertical = 7.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = HsrData.characterIconPath(id = c.id, name = ch.name),
                                width = 34.dp, height = 34.dp,
                                placeholderText = ch.name,
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(Modifier.width(9.dp))
                            Text(ch.name, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("Lv.${c.level}", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) } }
    )
}

// ==================== 光锥库 ====================

@Composable
fun ConeLibraryScreen(store: RosterStore, onBack: () -> Unit) {
    HsrReady2 {
        var ver by remember { mutableStateOf(0) }
        var showAdd by remember { mutableStateOf(false) }
        var editOwned by remember { mutableStateOf<OwnedLightcone?>(null) }
        var equipTarget by remember { mutableStateOf<OwnedLightcone?>(null) }
        var deleteTarget by remember { mutableStateOf<OwnedLightcone?>(null) }
        var query by remember { mutableStateOf("") }
        var equippedOnly by remember { mutableStateOf(false) }
        val cones = remember(ver) { store.lightcones.toList() }
        val filteredCones = remember(cones, query, equippedOnly) {
            val q = query.trim()
            cones.filter { o ->
                (!equippedOnly || o.equippedBy != null) &&
                    (q.isEmpty() || (HsrData.lightcone(o.cone.id)?.name ?: "").contains(q))
            }
        }

        Column(Modifier.fillMaxSize()) {
            ScreenTopBar("光锥", onBack = onBack, trailing = {
                TextButton(onClick = { showAdd = true }) {
                    Text("添加光锥", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            })
            if (cones.isNotEmpty()) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索光锥名")
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val sel = equippedOnly
                        Text(
                            if (sel) "仅穿戴中" else "全部光锥",
                            color = if (sel) Color.White else TextPrimary, fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (sel) Accent else AppSurfaceHi)
                                .clickable { equippedOnly = !equippedOnly }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Text("共 ${filteredCones.size} 把", color = Dim, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
            if (cones.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("光锥库是空的", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "点右上角「添加光锥」，录入你拥有的光锥（等级 / 叠影），\n可穿戴给角色，和游戏内一样计入面板。",
                        color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
                ) {
                    if (filteredCones.isEmpty()) item { Text("没有符合条件的光锥", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp)) }
                    items(filteredCones, key = { it.uid }) { owned ->
                        val info = HsrData.lightcone(owned.cone.id)
                        val eqName = owned.equippedBy?.let { HsrData.character(it)?.name ?: it }
                        Column(Modifier.fillMaxWidth().clickable { editOwned = owned }.padding(top = 12.dp, bottom = 2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WikiIcon(
                                    path = HsrData.assetPath(info?.icon),
                                    width = 46.dp, height = 46.dp,
                                    placeholderText = info?.name?.take(1) ?: "锥",
                                    shape = RoundedCornerShape(9.dp),
                                    fit = true
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(info?.name ?: owned.cone.id, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Text("Lv.${owned.cone.level} · 叠影${owned.cone.superimpose}", color = TextSecondary, fontSize = 12.sp)
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        (info?.let { "${it.rarity}★ ${it.pathName}" } ?: "") + "   " + (if (eqName != null) "穿戴中：$eqName" else "未穿戴"),
                                        color = if (eqName != null) Accent else Dim, fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) {
                            val eq = owned.equippedBy
                            Text(
                                if (eq == null) "穿戴" else "卸下",
                                color = Accent, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        if (eq == null) equipTarget = owned else { store.unequipCone(owned); ver++ }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Text(
                                "删除", color = Danger, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { deleteTarget = owned }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(AppBorder))
                    }
                }
            }
        }

        if (showAdd) {
            ConePickDialog(
                title = "添加光锥",
                onDismiss = { showAdd = false },
                onPick = { id ->
                    store.addOwnedCone(RosterLightcone(id, 80, 6, 1))
                    showAdd = false; ver++
                }
            )
        }
        editOwned?.let { owned ->
            ConeEditDialog(
                owned = owned,
                onDismiss = { editOwned = null },
                onSave = { c -> store.updateOwnedCone(owned, c); editOwned = null; ver++ }
            )
        }
        equipTarget?.let { owned ->
            CharacterPickForEquip(store, onDismiss = { equipTarget = null }) { charId ->
                store.equipCone(charId, owned)
                equipTarget = null; ver++
            }
        }
        deleteTarget?.let { owned ->
            AlertDialog(
                onDismissRequest = { deleteTarget = null },
                title = { Text("删除光锥") },
                text = { Text("从光锥库删除这把光锥？" + if (owned.equippedBy != null) "（会同时从角色身上卸下）" else "") },
                confirmButton = {
                    TextButton(onClick = { store.deleteOwnedCone(owned); deleteTarget = null; ver++ }) { Text("删除", color = Danger) }
                },
                dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消", color = TextSecondary) } }
            )
        }
    }
}

@Composable
private fun ConeEditDialog(owned: OwnedLightcone, onDismiss: () -> Unit, onSave: (RosterLightcone) -> Unit) {
    val info = HsrData.lightcone(owned.cone.id)
    var lv by remember { mutableStateOf(owned.cone.level.toFloat()) }
    var sup by remember { mutableStateOf(owned.cone.superimpose) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(info?.name ?: "光锥") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WikiIcon(
                        path = HsrData.assetPath(info?.icon),
                        width = 52.dp, height = 52.dp,
                        placeholderText = info?.name?.take(1) ?: "锥",
                        shape = RoundedCornerShape(9.dp),
                        fit = true
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("等级 Lv.${lv.toInt()} · 晋阶 ${defaultPromotion(lv.toInt())}", color = TextPrimary, fontSize = 14.sp)
                }
                Spacer(Modifier.height(4.dp))
                Slider(value = lv, onValueChange = { lv = it }, valueRange = 1f..80f, steps = 78)
                Spacer(Modifier.height(6.dp))
                Text("叠影 $sup 阶", color = TextPrimary, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in 1..5) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (s == sup) Accent else AppSurfaceHi)
                                .clickable { sup = s }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("$s", color = if (s == sup) Color.White else TextPrimary, fontSize = 13.sp) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val level = lv.toInt().coerceIn(1, 80)
                onSave(owned.cone.copy(level = level, promotion = defaultPromotion(level), superimpose = sup))
            }) { Text("保存", color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) } }
    )
}

@Composable
internal fun ConePickDialog(title: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val all = remember {
        HsrData.lightconeList.sortedWith(compareByDescending<com.gameshelper.app.hsr.HsrLightcone> { it.rarity }.thenByDescending { it.releaseOrder })
    }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) all else all.filter { it.name.lowercase().contains(q) || it.pathName.contains(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索光锥名 / 命途")
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(400.dp)) {
                    items(filtered, key = { it.id }) { lc ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onPick(lc.id) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = HsrData.assetPath(lc.icon),
                                width = 42.dp, height = 42.dp,
                                placeholderText = lc.name.take(1),
                                shape = RoundedCornerShape(8.dp),
                                fit = true
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(lc.name, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${lc.rarity}★ ${lc.pathName}", color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) } }
    )
}
