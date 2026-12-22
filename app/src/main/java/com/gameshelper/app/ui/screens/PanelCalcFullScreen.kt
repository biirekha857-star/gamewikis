package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrCharacter
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrLightcone
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.PanelResult
import com.gameshelper.app.hsr.RosterCharacter
import com.gameshelper.app.hsr.RosterLightcone
import com.gameshelper.app.hsr.RosterRelic
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.defaultPromotion
import com.gameshelper.app.hsr.promotionsAtLevel
import com.gameshelper.app.ui.components.AlertDialog as AppAlertDialog
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.Green
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import java.util.Locale

/**
 * 角色面板计算（完整版）：
 * 复用 HsrPanel 的 1:1 复刻算法，把等级/晋阶、星魂、行迹（属性节点 + 大行迹）、
 * 光锥（等级/叠影/命途）、遗器（部位/等级/主副词条）全部计入总面板，
 * 点任意属性可查看来源明细。
 */
@Composable
fun PanelCalcScreen(repo: com.gameshelper.app.wiki.WikiRepository, meta: com.gameshelper.app.wiki.WikiMeta, onBack: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val rosterStore = remember { RosterStore(ctx).also { it.load() } }

    var charId by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableStateOf(80) }
    var promotion by remember { mutableStateOf(6) }
    var eidolon by remember { mutableStateOf(0) }
    val traces = remember { mutableStateListOf<String>() }
    val major = remember { mutableStateListOf(true, true, true) }
    var lightcone by remember { mutableStateOf<RosterLightcone?>(null) }
    val relics = remember { mutableStateListOf<Pair<String, RosterRelic?>>() } // 固定 6 槽

    var showCharPicker by remember { mutableStateOf(false) }
    var showConePicker by remember { mutableStateOf(false) }
    var editLevel by remember { mutableStateOf(false) }
    var editEidolon by remember { mutableStateOf(false) }
    var editTraces by remember { mutableStateOf(false) }
    var editSlot by remember { mutableStateOf<String?>(null) }
    var statDetail by remember { mutableStateOf<String?>(null) }

    if (relics.isEmpty()) {
        for (s in HsrStats.SLOT_ORDER) relics += s to null
    }

    HsrReady2 {
        val ch = charId?.let { HsrData.character(it) }
        val rc: RosterCharacter? = ch?.let { c ->
            RosterCharacter(
                id = c.id,
                level = level,
                promotion = promotion.coerceIn(0, 6),
                eidolon = eidolon.coerceIn(0, 6),
                lightcone = lightcone,
                relics = relics.mapNotNull { it.second }.associate { r -> (HsrData.piece(r.pieceId)?.slot ?: "") to r }.filterKeys { it.isNotEmpty() },
                traces = traces.toList(),
                majorTraces = major.toList(),
            )
        }
        val panel: PanelResult? = remember(rc) { rc?.let { runCatching { HsrPanel.compute(it) }.getOrNull() } }
        val errMsg: String? = remember(rc) { rc?.let { runCatching { HsrPanel.compute(it) }.exceptionOrNull()?.message } }

        Column(Modifier.fillMaxSize().background(AppBg).verticalScroll(rememberScrollState())) {
            ScreenTopBar("角色面板计算", onBack = onBack)
            Column(Modifier.pagePadding()) {
                PageHeading("PANEL CALC", "角色面板计算", "等级、行迹、光锥与遗器全部计入，点属性看来源。")
                Spacer(Modifier.height(14.dp))
                // 角色选择
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppSurface)
                        .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
                        .clickable { showCharPicker = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("角色", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(52.dp))
                    if (ch != null) {
                        WikiIcon(HsrData.characterIconPath(ch.id), width = 28.dp, height = 28.dp, placeholderText = ch.name, shape = RoundedCornerShape(7.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(ch?.name ?: "点击选择角色", color = if (ch == null) Dim else TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("切换", color = Accent, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))

                if (ch == null) {
                    Text("先选择角色", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    // ---- 属性面板 ----
                    if (panel != null) {
                        StatGrid(panel) { statDetail = it }
                        Spacer(Modifier.height(4.dp))
                        Text("点任意属性可查看该项的来源明细（基础值 / 光锥 / 行迹 / 遗器）", color = Dim, fontSize = 11.sp)
                    } else if (errMsg != null) {
                        Text("面板计算失败：$errMsg", color = Danger, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(14.dp))

                    // 载入仓库配置
                    val inRoster = rosterStore.get(ch.id)
                    if (inRoster != null) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(
                                "用「我的角色」的配置填充", color = Accent, fontSize = 12.sp,
                                modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(AccentSoft)
                                    .clickable {
                                        val r = rosterStore.get(ch.id) ?: return@clickable
                                        level = r.level; promotion = r.promotion; eidolon = r.eidolon
                                        lightcone = r.lightcone
                                        traces.clear(); traces.addAll(r.traces)
                                        major.clear(); major.addAll(r.majorTraces.let { if (it.size >= 3) it.take(3) else it + List(3 - it.size) { false } })
                                        for (i in relics.indices) {
                                            val slot = relics[i].first
                                            relics[i] = slot to r.relics[slot]
                                        }
                                    }.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    // ---- 配置 ----
                    SectionHeader("配置")
                    ConfigRow("等级", "Lv.$level · 晋阶 $promotion") { editLevel = true }
                    val eids = HsrData.eidolons[ch.id] ?: emptyList()
                    ConfigRow("星魂", if (eidolon == 0) "未解锁星魂" else "E$eidolon ${eids.getOrNull(eidolon - 1)?.name ?: ""}") { editEidolon = true }
                    val traceKeys = ch.statTraces.keys.toList()
                    val activeTraces = traces.count { it in traceKeys }
                    ConfigRow("行迹", "属性节点 $activeTraces/${traceKeys.size} · 大行迹 ${major.count { it }}/3") { editTraces = true }
                    val lcInfo = lightcone?.let { HsrData.lightcone(it.id) }
                    ConfigRow(
                        "光锥",
                        if (lightcone != null && lcInfo != null) "${lcInfo.name} Lv.${lightcone!!.level} 叠影${lightcone!!.superimpose}" else "未装备",
                        iconPath = HsrData.lightconeIconPath(lightcone?.id)
                    ) { showConePicker = true }

                    Spacer(Modifier.height(14.dp))
                    SectionHeader("遗器")
                    for (slot in HsrStats.SLOT_ORDER) {
                        val rel = relics.firstOrNull { it.first == slot }?.second
                        val pc = rel?.let { HsrData.piece(it.pieceId) }
                        val desc = if (rel == null || pc == null) "未装备" else {
                            val sname = HsrData.relicSet(pc.setId)?.name ?: "套装 ${pc.setId}"
                            val md = HsrData.mainAffixes[pc.mainGroup]?.get(rel.mainAffix)
                            buildString {
                                append(sname).append(" +").append(rel.level)
                                if (md != null) {
                                    append(" · ").append(HsrStats.typeLabel(md.type)).append(" ")
                                    append(HsrStats.formatAffixValue(md.type, md.base + md.step * rel.level))
                                }
                            }
                        }
                        ConfigRow(HsrStats.SLOT_NAMES[slot] ?: slot, desc, iconPath = HsrData.relicPieceIconPath(pc)) { editSlot = slot }
                    }
                    Spacer(Modifier.height(30.dp))
                }
            }
        }

        // ---- 角色选择 ----
        if (showCharPicker) {
            CharPickDialog(onDismiss = { showCharPicker = false }) { c ->
                charId = c.id
                level = 80; promotion = 6; eidolon = 0
                traces.clear(); traces.addAll(c.statTraces.keys)
                major.clear(); major.addAll(listOf(true, true, true))
                lightcone = null
                for (i in relics.indices) relics[i] = relics[i].first to null
                showCharPicker = false
            }
        }

        if (ch != null) {
            // ---- 等级 ----
            if (editLevel) {
                var lv by remember { mutableStateOf(level.toFloat()) }
                AppAlertDialog(
                    onDismissRequest = { editLevel = false },
                    title = { Text("等级") },
                    text = {
                        Column {
                            Text("Lv.${lv.toInt()} · 晋阶 ${promotionsAtLevel(lv.toInt()).last()}", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(8.dp))
                            Slider(value = lv, onValueChange = { lv = it }, valueRange = 1f..80f, steps = 78,
                                colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = AppBorder))
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val l = lv.toInt().coerceIn(1, 80)
                            level = l; promotion = defaultPromotion(l); editLevel = false
                        }) { Text("确定", color = Accent) }
                    },
                    dismissButton = { TextButton(onClick = { editLevel = false }) { Text("取消", color = TextSecondary) } }
                )
            }

            // ---- 星魂 ----
            if (editEidolon) {
                val eids = HsrData.eidolons[ch.id] ?: emptyList()
                AppAlertDialog(
                    onDismissRequest = { editEidolon = false },
                    title = { Text("星魂") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            for (e in 0..6) {
                                val info = if (e in 1..6) eids.getOrNull(e - 1) else null
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(if (e == eidolon) AccentSoft else Color.Transparent)
                                        .clickable { eidolon = e; editEidolon = false }
                                        .padding(vertical = 9.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (e == 0) "未解锁星魂" else "E$e", color = if (e == eidolon) Accent else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(64.dp))
                                    Text(info?.name ?: "—", color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { editEidolon = false }) { Text("关闭", color = Accent) } }
                )
            }

            // ---- 行迹 ----
            if (editTraces) {
                val traceKeys = ch.statTraces.keys.toList()
                val majorList = HsrData.skills[ch.id]?.majorTraces ?: emptyList()
                AppAlertDialog(
                    onDismissRequest = { editTraces = false },
                    title = { Text("行迹与技能") },
                    text = {
                        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                            Text("属性节点（${traceKeys.size} 个）", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            for (tid in traceKeys) {
                                val props = ch.statTraces[tid] ?: continue
                                val on = tid in traces
                                val label = props.joinToString(" / ") { p ->
                                    val name = HsrStats.NAMES[p.type] ?: p.type
                                    val v = if (p.type in HsrStats.FLOORED) p.value.toString() else String.format(Locale.US, "%.0f%%", p.value * 100)
                                    "$name +$v"
                                }
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                                        .background(if (on) AccentSoft else Color.Transparent)
                                        .clickable { if (on) traces.remove(tid) else traces.add(tid) }
                                        .padding(vertical = 7.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(if (on) Accent else AppSurfaceHi))
                                    Spacer(Modifier.width(8.dp))
                                    Text(label, color = if (on) TextPrimary else TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (majorList.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text("大行迹", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                for (i in majorList.indices) {
                                    if (i >= 3) break
                                    val on = major[i]
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                                            .background(if (on) AccentSoft else Color.Transparent)
                                            .clickable { major[i] = !on }
                                            .padding(vertical = 7.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(if (on) Accent else AppSurfaceHi))
                                        Spacer(Modifier.width(8.dp))
                                        Text(majorList[i].name, color = if (on) TextPrimary else TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("属性节点只影响面板属性；技能等级不影响面板数值。", color = Dim, fontSize = 11.sp)
                        }
                    },
                    confirmButton = { TextButton(onClick = { editTraces = false }) { Text("完成", color = Accent) } }
                )
            }

            // ---- 光锥 ----
            if (showConePicker) {
                ConePickDialog(
                    current = lightcone,
                    charPath = ch.path,
                    onDismiss = { showConePicker = false },
                    onPick = { picked ->
                        lightcone = picked
                        showConePicker = false
                    }
                )
            }

            // ---- 遗器槽位 ----
            editSlot?.let { slot ->
                RelicSlotDialog(
                    slot = slot,
                    current = relics.firstOrNull { it.first == slot }?.second,
                    onDismiss = { editSlot = null },
                    onSave = { newRelic ->
                        val idx = relics.indexOfFirst { it.first == slot }
                        if (idx >= 0) relics[idx] = slot to newRelic
                        editSlot = null
                    }
                )
            }

            // ---- 属性来源明细 ----
            statDetail?.let { stat ->
                if (panel != null) {
                    val entry = panel[stat]
                    AppAlertDialog(
                        onDismissRequest = { statDetail = null },
                        title = { Text(HsrStats.NAMES[stat] ?: stat) },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                SrcLine("基础值", panel.format(stat, entry.base))
                                if (entry.sources.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    for (s in entry.sources) {
                                        val v = if (stat in HsrStats.FLOORED) String.format(Locale.US, "%.1f", s.value) else String.format(Locale.US, "%.1f%%", s.value * 100)
                                        SrcLine(s.label, "+$v")
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                SrcLine("合计", panel.display(stat))
                            }
                        },
                        confirmButton = { TextButton(onClick = { statDetail = null }) { Text("关闭", color = Accent) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
private fun ConfigRow(label: String, value: String, iconPath: String = "", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconPath.isNotEmpty()) {
            WikiIcon(iconPath, width = 30.dp, height = 30.dp, placeholderText = label.take(1), shape = RoundedCornerShape(7.dp), fit = true)
            Spacer(Modifier.width(10.dp))
        }
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(60.dp))
        Text(value, color = TextPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("›", color = Dim, fontSize = 16.sp)
    }
}

@Composable
private fun SrcLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatGrid(panel: PanelResult, onStat: (String) -> Unit) {
    val shown = ArrayList<String>()
    for (s in HsrStats.CORE) shown += s
    for (s in HsrStats.ORDER) if (s !in shown && panel.total(s) > 0.0001) shown += s
    var i = 0
    while (i < shown.size) {
        Row(Modifier.fillMaxWidth()) {
            for (k in 0..1) {
                val stat = shown.getOrNull(i + k)
                if (stat == null) {
                    Spacer(Modifier.weight(1f))
                } else {
                    val delta = panel.delta(stat)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onStat(stat) }.padding(vertical = 8.dp, horizontal = 10.dp)
                    ) {
                        Text(HsrStats.NAMES[stat] ?: stat, color = TextSecondary, fontSize = 11.sp)
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(panel.display(stat), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            if (delta.isNotEmpty()) {
                                Spacer(Modifier.width(5.dp))
                                Text(delta, color = Green, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        i += 2
    }
}

@Composable
private fun CharPickDialog(onDismiss: () -> Unit, onPick: (HsrCharacter) -> Unit) {
    var query by remember { mutableStateOf("") }
    val all = remember {
        HsrData.characterList.sortedWith(compareBy<HsrCharacter> { it.releaseOrder }.thenBy { it.name })
    }
    val filtered = remember(query) {
        if (query.isBlank()) all else all.filter { it.name.contains(query, ignoreCase = true) }
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择角色", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索角色名")
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
                    items(filtered, key = { it.id }) { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(HsrData.characterIconPath(c.id), width = 28.dp, height = 28.dp, placeholderText = c.name, shape = RoundedCornerShape(7.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(c.name, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${c.pathName} · ${c.elementName}", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) } }
    )
}

@Composable
private fun ConePickDialog(current: RosterLightcone?, charPath: String, onDismiss: () -> Unit, onPick: (RosterLightcone?) -> Unit) {
    var query by remember { mutableStateOf("") }
    var pickedId by remember { mutableStateOf<String?>(null) }
    var lv by remember { mutableStateOf((current?.level ?: 80).toFloat()) }
    var superpose by remember { mutableStateOf(current?.superimpose ?: 1) }
    val all = remember {
        HsrData.lightconeList.sortedWith(compareByDescending<HsrLightcone> { it.pathName == charPath }.thenByDescending { it.rarity }.thenBy { it.name })
    }
    val filtered = remember(query) { if (query.isBlank()) all else all.filter { it.name.contains(query, ignoreCase = true) } }
    val picked = pickedId?.let { HsrData.lightcone(it) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择光锥", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                if (picked == null) {
                    SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索光锥名")
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.fillMaxWidth().height(320.dp)) {
                        items(filtered, key = { it.id }) { lc ->
                            Row(
                                Modifier.fillMaxWidth().clickable { pickedId = lc.id }.padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                WikiIcon(HsrData.lightconeIconPath(lc.id), width = 26.dp, height = 34.dp, placeholderText = lc.name.take(1), shape = RoundedCornerShape(6.dp), fit = true)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(lc.name, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${lc.rarity}★ ${lc.pathName}" + if (lc.pathName == charPath) " · 命途匹配" else "", color = if (lc.pathName == charPath) Accent else TextSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WikiIcon(HsrData.lightconeIconPath(picked.id), width = 30.dp, height = 40.dp, placeholderText = picked.name.take(1), shape = RoundedCornerShape(7.dp), fit = true)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(picked.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("${picked.rarity}★ ${picked.pathName}" + if (picked.pathName == charPath) " · 命途匹配（加成生效）" else " · 命途不符（技能加成不生效）", color = if (picked.pathName == charPath) Accent else Danger, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("等级：${lv.toInt()}", color = TextSecondary, fontSize = 12.sp)
                    Slider(value = lv, onValueChange = { lv = it }, valueRange = 1f..80f, steps = 78,
                        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = AppBorder))
                    Spacer(Modifier.height(6.dp))
                    Text("叠影：$superpose", color = TextSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (k in 1..5) {
                            Text(
                                "$k", color = if (k == superpose) Color.White else TextPrimary, fontSize = 12.sp,
                                modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(if (k == superpose) Accent else AppSurfaceHi)
                                    .clickable { superpose = k }.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onPick(RosterLightcone(picked.id, lv.toInt().coerceIn(1, 80), defaultPromotion(lv.toInt()), superpose)) }) { Text("确定", color = Accent) }
                        TextButton(onClick = { pickedId = null }) { Text("重选", color = TextSecondary) }
                    }
                }
                if (current != null && picked == null) {
                    Text("清除光锥", color = Danger, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onPick(null) }.padding(vertical = 6.dp, horizontal = 4.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = TextSecondary) } }
    )
}
