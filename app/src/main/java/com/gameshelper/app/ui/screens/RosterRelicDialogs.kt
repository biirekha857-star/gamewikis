package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.RelicPiece
import com.gameshelper.app.hsr.RosterRelic
import com.gameshelper.app.hsr.RosterSubAffix
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary

/** 遗器槽位编辑弹窗（选择遗器部位 -> 等级 / 主词条 / 副词条 校验与编辑） */
@Composable
internal fun RelicSlotDialog(
    slot: String,
    current: RosterRelic?,
    onDismiss: () -> Unit,
    onSave: (RosterRelic?) -> Unit
) {
    var relic by remember { mutableStateOf(current) }
    var pickSubIdx by remember { mutableStateOf<Int?>(null) }
    val piece = relic?.let { HsrData.piece(it.pieceId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(HsrStats.SLOT_NAMES[slot] ?: slot) },
        text = {
            val cur = relic
            if (cur == null || piece == null) {
                RelicPiecePicker(slot) { p ->
                    val firstMain = HsrData.mainAffixes[p.mainGroup]?.keys?.minByOrNull { it.toIntOrNull() ?: 0 } ?: "1"
                    relic = RosterRelic(p.id, 0, firstMain, emptyList())
                }
            } else {
                val error = HsrPanel.validateRelic(cur)
                val set = HsrData.relicSet(piece.setId)
                var showMain by remember(cur.pieceId) { mutableStateOf(false) }
                val maxLv = piece.rarity * 3
                Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WikiIcon(
                            path = HsrData.relicPieceIconPath(piece),
                            width = 44.dp, height = 44.dp,
                            placeholderText = HsrStats.SLOT_NAMES[piece.slot]?.take(1) ?: "遗",
                            shape = RoundedCornerShape(9.dp),
                            fit = true
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${set?.name ?: "套装 ${piece.setId}"} · ${piece.name}",
                                color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text("${piece.rarity}★ ${HsrStats.SLOT_NAMES[piece.slot] ?: piece.slot}", color = TextSecondary, fontSize = 12.sp)
                        }
                        Text(
                            "更换遗器", color = Accent, fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { relic = null }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    // 等级
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("强化等级", color = TextSecondary, fontSize = 12.sp)
                        Spacer(Modifier.width(8.dp))
                        Text("+${cur.level} / +$maxLv", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Slider(
                        value = cur.level.toFloat(),
                        onValueChange = { v ->
                            val nl = v.toInt().coerceIn(0, maxLv)
                            relic = cur.copy(level = nl)
                        },
                        valueRange = 0f..maxLv.toFloat(),
                        steps = if (maxLv > 1) maxLv - 1 else 0
                    )

                    // 主词条
                    val mainDef = HsrData.mainAffixes[piece.mainGroup]?.get(cur.mainAffix)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { showMain = !showMain }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("主词条", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(52.dp))
                        Text(
                            if (mainDef != null) "${HsrStats.typeLabel(mainDef.type)} ${HsrStats.formatAffixValue(mainDef.type, mainDef.base + mainDef.step * cur.level)}" else "未选择",
                            color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f)
                        )
                        Text("切换", color = Accent, fontSize = 11.sp)
                        Spacer(Modifier.width(2.dp))
                        Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(14.dp))
                    }
                    if (showMain) {
                        val options = HsrData.mainAffixes[piece.mainGroup] ?: emptyMap()
                        val sorted = options.entries.sortedBy { it.key.toIntOrNull() ?: 0 }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(AppSurfaceHi).padding(4.dp)) {
                            for ((k, def) in sorted) {
                                val mainType = options[k]?.type
                                val subTypes = cur.subAffixes.mapNotNull {
                                    HsrData.subAffixes[piece.subGroup]?.get(it.affix)?.type
                                }.toSet()
                                val conflict = k != cur.mainAffix && mainType != null && mainType in subTypes
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (k == cur.mainAffix) AccentSoft else Color.Transparent)
                                        .clickable(enabled = !conflict) {
                                            relic = cur.copy(mainAffix = k)
                                            showMain = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        HsrStats.typeLabel(def.type),
                                        color = if (conflict) Dim else if (k == cur.mainAffix) Accent else TextPrimary,
                                        fontSize = 13.sp
                                    )
                                    Spacer(Modifier.weight(1f))
                                    if (conflict) {
                                        Text("与副词条冲突", color = Dim, fontSize = 11.sp)
                                    } else {
                                        Text(
                                            HsrStats.formatAffixValue(def.type, def.base + def.step * cur.level),
                                            color = TextSecondary, fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    // 副词条
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("副词条 ${cur.subAffixes.size}/4 条", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        if (cur.subAffixes.isNotEmpty()) {
                            val maxPer = 1 + cur.level / 3
                            val r3 = cur.level / 3
                            val maxSum = maxOf(0, piece.rarity - 1) + r3
                            val targetSum = if (cur.subAffixes.size >= 4) maxOf(maxSum, cur.subAffixes.size) else cur.subAffixes.size
                            Text(
                                "补满到 $targetSum 次", color = Accent, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val n = cur.subAffixes.size
                                        val counts = IntArray(n) { 1 }
                                        var remain = targetSum - n
                                        var guard = 0
                                        while (remain > 0 && guard++ < 200) {
                                            val i = guard % n
                                            if (counts[i] < maxPer) { counts[i]++; remain-- }
                                        }
                                        relic = cur.copy(subAffixes = cur.subAffixes.mapIndexed { i, s -> s.copy(count = counts[i]) })
                                    }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        if (cur.subAffixes.size < 4) {
                            Text(
                                "＋ 添加副词条", color = Accent, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val subMap = HsrData.subAffixes[piece.subGroup] ?: emptyMap()
                                        val mainType = HsrData.mainAffixes[piece.mainGroup]?.get(cur.mainAffix)?.type
                                        val usedTypes = cur.subAffixes.mapNotNull { subMap[it.affix]?.type }.toSet()
                                        val next = subMap.keys.filter { k ->
                                            val t = subMap[k]?.type
                                            t != null && k !in cur.subAffixes.map { it.affix } && t != mainType && t !in usedTypes
                                        }.minByOrNull { it.toIntOrNull() ?: 0 }
                                        if (next != null) {
                                            relic = cur.copy(subAffixes = cur.subAffixes + RosterSubAffix(next, 1, 0))
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    cur.subAffixes.forEachIndexed { idx, s ->
                        val def = HsrData.subAffixes[piece.subGroup]?.get(s.affix)
                        val typeName = if (def != null) HsrStats.typeLabel(def.type) else "未知词条"
                        val valueText = if (def != null) HsrStats.formatAffixValue(def.type, def.base * s.count + def.step * s.step) else ""
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp)).background(AppSurfaceHi)
                                .padding(horizontal = 9.dp, vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    typeName, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                                        .clickable { pickSubIdx = idx }.padding(vertical = 2.dp)
                                )
                                Text(valueText, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(8.dp))
                                Text("更换", color = Accent, fontSize = 11.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { pickSubIdx = idx }
                                        .padding(horizontal = 3.dp, vertical = 2.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "删除", color = Dim, fontSize = 11.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                                        val list = cur.subAffixes.toMutableList()
                                        list.removeAt(idx)
                                        relic = cur.copy(subAffixes = list)
                                    }.padding(horizontal = 3.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("命中次数", color = TextSecondary, fontSize = 11.sp)
                                Spacer(Modifier.width(4.dp))
                                SmallStepper("次", s.count, 1, 20) { nv ->
                                    val list = cur.subAffixes.toMutableList()
                                    list[idx] = s.copy(count = nv)
                                    relic = cur.copy(subAffixes = list)
                                }
                                Spacer(Modifier.width(12.dp))
                                Text("档位", color = TextSecondary, fontSize = 11.sp)
                                Spacer(Modifier.width(4.dp))
                                SmallStepper("档", s.step, 0, 2 * s.count) { nv ->
                                    val list = cur.subAffixes.toMutableList()
                                    list[idx] = s.copy(step = nv)
                                    relic = cur.copy(subAffixes = list)
                                }
                            }
                        }
                    }
                    if (cur.subAffixes.isEmpty()) {
                        Text("还没有副词条。+0 时可以为空；强化后点「添加副词条」，再填写每条的出现次数。", color = Dim, fontSize = 11.sp, lineHeight = 16.sp)
                    } else {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "命中次数 = 该词条出现的总次数（初始 1 次，每次强化命中 +1）；档位 = 数值档位，0 为最低档、越高数值越大（每次命中最多 +2 档）。",
                            color = Dim, fontSize = 10.sp, lineHeight = 15.sp
                        )
                    }

                    // 套装效果
                    if (set != null && set.desc.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("套装效果", color = TextPrimary, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        for (d in set.desc) {
                            Text("· $d", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                    }
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = Danger, fontSize = 12.sp)
                    }
                }

                // 副词条选项（嵌套弹窗）
                val pidx = pickSubIdx
                if (pidx != null && pidx < cur.subAffixes.size) {
                    val subMap = HsrData.subAffixes[piece.subGroup] ?: emptyMap()
                    val usedByOthers = cur.subAffixes.filterIndexed { i, _ -> i != pidx }
                        .mapNotNull { subMap[it.affix]?.type }.toSet()
                    val mainType = HsrData.mainAffixes[piece.mainGroup]?.get(cur.mainAffix)?.type
                    AlertDialog(
                        onDismissRequest = { pickSubIdx = null },
                        title = { Text("选择副词条") },
                        text = {
                            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                                for ((k, d) in subMap.entries.sortedBy { it.key.toIntOrNull() ?: 0 }) {
                                    val conflict = d.type == mainType || d.type in usedByOthers
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (k == cur.subAffixes[pidx].affix) AccentSoft else Color.Transparent)
                                            .clickable(enabled = !conflict) {
                                                val list = cur.subAffixes.toMutableList()
                                                list[pidx] = list[pidx].copy(affix = k)
                                                relic = cur.copy(subAffixes = list)
                                                pickSubIdx = null
                                            }
                                            .padding(horizontal = 8.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            HsrStats.typeLabel(d.type),
                                            color = if (conflict) Dim else if (k == cur.subAffixes[pidx].affix) Accent else TextPrimary,
                                            fontSize = 13.sp
                                        )
                                        Spacer(Modifier.weight(1f))
                                        if (conflict) Text("冲突", color = Dim, fontSize = 11.sp)
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { pickSubIdx = null }) { Text("取消", color = TextSecondary) } }
                    )
                }
            }
        },
        confirmButton = {
            val r = relic
            if (r != null) {
                val valid = HsrPanel.validateRelic(r) == null
                TextButton(
                    onClick = { onSave(r); onDismiss() },
                    enabled = valid
                ) { Text("保存", color = if (valid) Accent else Dim) }
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val r = relic
                if (r != null && current != null) {
                    TextButton(onClick = { onSave(null); onDismiss() }) { Text("卸下", color = Danger) }
                }
                TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) }
            }
        }
    )
}

@Composable
private fun SmallStepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "−", color = if (value > min) TextPrimary else Dim, fontSize = 14.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(enabled = value > min) { onChange((value - 1).coerceAtLeast(min)) }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
        Text("$value", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.width(16.dp), textAlign = TextAlign.Center)
        Text(
            "+", color = if (value < max) TextPrimary else Dim, fontSize = 14.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(enabled = value < max) { onChange((value + 1).coerceAtMost(max)) }
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun RelicPiecePicker(slot: String, onPick: (RelicPiece) -> Unit) {
    var query by remember { mutableStateOf("") }
    var fiveStarOnly by remember { mutableStateOf(true) }
    val all = remember(slot) {
        HsrData.pieces.values.filter { it.slot == slot }.sortedWith(
            compareByDescending<RelicPiece> { it.rarity }.thenBy { HsrData.relicSet(it.setId)?.name ?: "" }
        )
    }
    val filtered = remember(query, fiveStarOnly) {
        val q = query.trim()
        all.filter { p ->
            (!fiveStarOnly || p.rarity == 5) &&
                (q.isEmpty() || p.name.contains(q) || (HsrData.relicSet(p.setId)?.name ?: "").contains(q))
        }
    }
    Column {
        SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索遗器 / 套装名")
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (fiveStarOnly) "仅五星" else "全部星级",
                color = if (fiveStarOnly) Accent else TextSecondary, fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { fiveStarOnly = !fiveStarOnly }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
            Spacer(Modifier.weight(1f))
            Text("共 ${filtered.size} 件", color = Dim, fontSize = 11.sp)
        }
        Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.height(330.dp)) {
            items(filtered, key = { it.id }) { p ->
                val setName = HsrData.relicSet(p.setId)?.name ?: "套装 ${p.setId}"
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WikiIcon(
                        path = HsrData.relicPieceIconPath(p),
                        width = 40.dp, height = 40.dp,
                        placeholderText = HsrStats.SLOT_NAMES[p.slot]?.take(1) ?: "遗",
                        shape = RoundedCornerShape(8.dp),
                        fit = true
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.rarity}★ · $setName", color = TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
