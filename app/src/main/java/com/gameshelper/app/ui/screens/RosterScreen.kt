package com.gameshelper.app.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import com.gameshelper.app.ui.components.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrCharacter
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrImport
import com.gameshelper.app.hsr.HsrLightcone
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.PanelResult
import com.gameshelper.app.hsr.RelicPiece
import com.gameshelper.app.hsr.RosterCharacter
import com.gameshelper.app.hsr.RosterLightcone
import com.gameshelper.app.hsr.RosterRelic
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.RosterSubAffix
import com.gameshelper.app.hsr.defaultPromotion
import com.gameshelper.app.hsr.promotionsAtLevel
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.EmptyStateCard
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.components.ScreenTopBar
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
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------- 数据就绪等待 ----------------

@Composable
private fun HsrReady(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { HsrData.ensure(ctx) }
        ready = true
    }
    if (ready) {
        content()
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
    }
}

// ---------------- 角色列表 ----------------

@Composable
fun RosterListScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    store: RosterStore,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenMysImport: () -> Unit = {}
) {
    HsrReady {
        // 触发刷新用
        var version by remember { mutableStateOf(0) }
        var showAdd by remember { mutableStateOf(false) }
        var importMsg by remember { mutableStateOf<String?>(null) }
        var trailblazer by remember { mutableStateOf(store.trailblazer) }
        val ctx = LocalContext.current
        val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                }.onSuccess { txt ->
                    val imported = HsrImport.parseCharacters(txt)
                    if (imported.isEmpty()) {
                        importMsg = "没有识别到角色数据（需要含 characters 数组的扫描 JSON）"
                    } else {
                        for (c in imported) store.put(c)
                        version++
                        importMsg = "已导入 ${imported.size} 名角色：" + imported.joinToString("、") { HsrData.character(it.id)?.name ?: it.id }
                    }
                }.onFailure { importMsg = "读取文件失败：${it.message}" }
            }
        }
        val list = remember(version) {
            store.characters.values.sortedBy { HsrData.character(it.id)?.releaseOrder ?: 0 }
        }

        val pad = pagePadding()
        Column(Modifier.fillMaxSize().background(AppBg)) {
            ScreenTopBar("角色", onBack = onBack, trailing = {
                TextButton(onClick = onOpenMysImport) {
                    Text("米游社导入", color = Accent, fontSize = 13.sp)
                }
                TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                    Text("导入", color = TextSecondary, fontSize = 13.sp)
                }
                TextButton(onClick = { showAdd = true }) {
                    Text("添加角色", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            })
            Column(Modifier.padding(horizontal = pad)) {
                PageHeading("MY CHARACTERS", "我的角色", "录入或导入角色，算出和游戏一致的面板。")
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("开拓者", color = Dim, fontSize = 11.sp)
                    Spacer(Modifier.width(8.dp))
                    for ((key, label) in listOf("male" to "男", "female" to "女")) {
                        FilterTab(label, selected = trailblazer == key) {
                            trailblazer = key; store.trailblazer = key; store.save()
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Spacer(Modifier.weight(1f))
                }
                importMsg?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = Accent, fontSize = 11.sp, lineHeight = 16.sp)
                }
                Spacer(Modifier.height(6.dp))
            }
            if (list.isEmpty()) {
                Column(Modifier.padding(horizontal = pad).padding(top = 8.dp)) {
                    EmptyStateCard(
                        title = "还没有录入角色",
                        hint = "点右上角「添加角色」选一名角色，按游戏内等级 / 星魂 / 光锥 / 遗器录入后即可算出与游戏一致的面板。",
                        actionText = "添加角色",
                        onAction = { showAdd = true }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = pad, end = pad, top = 4.dp, bottom = 32.dp)
                ) {
                    items(list, key = { it.id }) { rc ->
                        val ch = HsrData.character(rc.id) ?: return@items
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(rc.id) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = repo.characterIcon(ch.name),
                                width = 46.dp, height = 46.dp,
                                placeholderText = ch.name,
                                shape = RoundedCornerShape(10.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(displayName(ch, trailblazer), color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Lv.${rc.level}", color = Dim, fontSize = 12.sp)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    buildString {
                                        append(ch.pathName).append(" · ").append(ch.elementName)
                                        append(" · 星魂 ").append(rc.eidolon)
                                        val lc = rc.lightcone?.let { HsrData.lightcone(it.id)?.name }
                                        append(" · ").append(lc ?: "未装备光锥")
                                    },
                                    color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(AppBorder))
                    }
                }
            }
        }

        if (showAdd) {
            CharacterPickDialog(
                title = "添加角色",
                trailblazer = trailblazer,
                onDismiss = { showAdd = false },
                onPick = { ch ->
                    store.put(RosterStore.defaultFor(ch.id))
                    version++
                    showAdd = false
                    onOpen(ch.id)
                }
            )
        }
    }
}

// ---------------- 角色详情 ----------------

@Composable
fun RosterDetailScreen(
    repo: WikiRepository,
    meta: WikiMeta,
    store: RosterStore,
    charId: String,
    onBack: () -> Unit
) {
    HsrReady {
        val ctx = LocalContext.current
        var rc by remember { mutableStateOf(store.characters[charId]) }
        val ch = HsrData.character(charId)
        if (rc == null || ch == null) {
            Column(Modifier.fillMaxSize().background(AppBg)) {
                ScreenTopBar("角色", onBack = onBack)
                Column(Modifier.pagePadding().padding(top = 12.dp)) {
                    EmptyStateCard(title = "角色不存在", hint = "这名角色可能已被移除，返回列表重新选择。")
                }
            }
            return@HsrReady
        }
        val roster = rc!!
        val panel: PanelResult? = remember(roster) {
            runCatching { HsrPanel.compute(roster) }.getOrNull()?.also { HsrPanel.applyCustom(it, roster.customStats) }
        }

        var editLevel by remember { mutableStateOf(false) }
        var editEidolon by remember { mutableStateOf(false) }
        var editTraces by remember { mutableStateOf(false) }
        var editBuild by remember { mutableStateOf(false) }
        var pickCone by remember { mutableStateOf(false) }
        var editCone by remember { mutableStateOf(false) }
        var editSlot by remember { mutableStateOf<String?>(null) }
        var statDetail by remember { mutableStateOf<String?>(null) }
        var confirmDelete by remember { mutableStateOf(false) }

        fun update(c: RosterCharacter) {
            store.put(c)
            rc = c
        }

        Column(
            Modifier.fillMaxSize().background(AppBg).verticalScroll(rememberScrollState())
        ) {
            ScreenTopBar(ch.name, onBack = onBack, trailing = {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("移除", color = Danger, fontSize = 14.sp)
                }
            })
            Column(Modifier.pagePadding()) {
                // 头部
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WikiIcon(
                        path = repo.characterIcon(ch.name),
                        width = 64.dp, height = 64.dp,
                        placeholderText = ch.name,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${ch.rarity}★ ${ch.pathName} · ${ch.elementName}",
                            color = TextSecondary, fontSize = 12.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Lv.${roster.level} · 晋阶 ${roster.promotion} · 星魂 ${roster.eidolon}",
                            color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                // 面板
                SectionHeader("面板")
                if (panel == null) {
                    Text(
                        "面板计算失败：${remember(roster) { runCatching { HsrPanel.compute(roster) }.exceptionOrNull()?.message }.orEmpty()}",
                        color = Danger, fontSize = 13.sp
                    )
                } else {
                    StatGrid(panel, roster.customStats.keys) { statDetail = it }
                    Spacer(Modifier.height(6.dp))
                    Text("点任意属性可查看该项的来源明细", color = Dim, fontSize = 11.sp)
                }
                Spacer(Modifier.height(20.dp))

                // 配置
                SectionHeader("配置")
                ConfigRow("等级", "Lv.${roster.level}（晋阶 ${roster.promotion}）") { editLevel = true }
                ConfigRow("星魂", "E${roster.eidolon}") { editEidolon = true }
                ConfigRow(
                    "行迹",
                    "属性节点 ${roster.traces.count { it in ch.statTraces }}/${ch.statTraces.size} · 大行迹 ${roster.majorTraces.count { it }}/3"
                ) { editTraces = true }
                val lc = roster.lightcone
                val lcInfo = lc?.let { HsrData.lightcone(it.id) }
                ConfigRow(
                    "光锥",
                    if (lc != null && lcInfo != null) "${lcInfo.name} Lv.${lc.level} 叠影${lc.superimpose}" else "未装备",
                    iconPath = HsrData.assetPath(lcInfo?.icon)
                ) { pickCone = true }
                if (lc != null && lcInfo != null) {
                    ConfigRow("光锥等级", "Lv.${lc.level}") { editCone = true }
                    ConfigRow("叠影", "${lc.superimpose} 阶") { editCone = true }
                }
                Spacer(Modifier.height(14.dp))
                SectionHeader("遗器")
                for (slot in HsrStats.SLOT_ORDER) {
                    val rel = roster.relics[slot]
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
                    ConfigRow(
                        HsrStats.SLOT_NAMES[slot] ?: slot,
                        desc,
                        iconPath = HsrData.relicPieceIconPath(pc)
                    ) { editSlot = slot }
                }
                Spacer(Modifier.height(16.dp))

                // 配装方案（多套保存/切换）
                SectionHeader("配装方案")
                if (roster.builds.isEmpty()) {
                    Text("还没有保存的配装。可以把当前等级/光锥/遗器/行迹存成方案，随时切换。", color = Dim, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(6.dp))
                }
                for (b in roster.builds) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(b.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Lv.${b.level} · E${b.eidolon} · 光锥 ${b.lightcone?.let { HsrData.lightcone(it.id)?.name } ?: "无"} · 遗器 ${b.relics.size} 件",
                                color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        TinyBtn("应用", Accent) { update(roster.applyBuild(b)) }
                        TinyBtn("删除", TextSecondary) { update(roster.copy(builds = roster.builds - b)) }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(AppBorder))
                }
                TinyBtn("＋ 保存当前配装", Accent) { editBuild = true }
                Spacer(Modifier.height(36.dp))
            }
        }

        // ---- 等级编辑 ----
        if (editLevel) {
            var lv by remember { mutableStateOf(roster.level.toFloat()) }
            AlertDialog(
                onDismissRequest = { editLevel = false },
                title = { Text("等级") },
                text = {
                    Column {
                        Text("Lv.${lv.toInt()} · 晋阶 ${promotionsAtLevel(lv.toInt()).last()}",
                            color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(8.dp))
                        Slider(
                            value = lv, onValueChange = { lv = it },
                            valueRange = 1f..80f, steps = 78
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val level = lv.toInt().coerceIn(1, 80)
                        update(roster.copy(level = level, promotion = defaultPromotion(level)))
                        editLevel = false
                    }) { Text("确定", color = Accent) }
                },
                dismissButton = { TextButton(onClick = { editLevel = false }) { Text("取消", color = TextSecondary) } }
            )
        }

        // ---- 星魂编辑 ----
        if (editEidolon) {
            val eids = HsrData.eidolons[charId] ?: emptyList()
            AlertDialog(
                onDismissRequest = { editEidolon = false },
                title = { Text("星魂") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        for (e in 0..6) {
                            val info = if (e in 1..6) eids.getOrNull(e - 1) else null
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (e == roster.eidolon) AccentSoft else Color.Transparent)
                                    .clickable {
                                        update(roster.copy(eidolon = e))
                                        editEidolon = false
                                    }
                                    .padding(vertical = 9.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (e == 0) "未解锁星魂" else "E$e", color = if (e == roster.eidolon) Accent else TextPrimary,
                                    fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(58.dp))
                                Text(
                                    info?.name ?: "—",
                                    color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { editEidolon = false }) { Text("关闭", color = Accent) } }
            )
        }

        // ---- 行迹与技能 ----
        if (editTraces) {
            val traceKeys = ch.statTraces.keys.toList()
            val majorList = HsrData.skills[charId]?.majorTraces ?: emptyList()
            val skillList = HsrData.skills[charId]?.skills?.filter { it.key == "basic" || it.key == "skill" || it.key == "ult" || it.key == "talent" } ?: emptyList()
            AlertDialog(
                onDismissRequest = { editTraces = false },
                title = { Text("行迹与技能") },
                text = {
                    Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("属性节点（${roster.traces.count { it in ch.statTraces }}/${traceKeys.size}）", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            TinyBtn("全选", Accent) { update(roster.copy(traces = traceKeys)) }
                            TinyBtn("清空", TextSecondary) { update(roster.copy(traces = emptyList())) }
                        }
                        for (tid in traceKeys) {
                            val props = ch.statTraces[tid] ?: continue
                            val on = tid in roster.traces
                            val label = props.joinToString("  ") { p -> HsrStats.typeLabel(p.type) + " +" + HsrStats.formatAffixValue(p.type, p.value) }
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                                    update(roster.copy(traces = if (on) roster.traces - tid else roster.traces + tid))
                                }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(if (on) Accent else AppBorder),
                                    contentAlignment = Alignment.Center
                                ) { if (on) Text("✓", color = Color.White, fontSize = 10.sp) }
                                Spacer(Modifier.width(8.dp))
                                Text(label, color = TextPrimary, fontSize = 12.sp)
                            }
                        }
                        if (majorList.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("大行迹（额外能力）", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            for (i in 0 until 3) {
                                val mt = roster.majorTraces.toMutableList().also { while (it.size < 3) it.add(true) }
                                val on = mt[i]
                                val info = majorList.getOrNull(i)
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                                        mt[i] = !on
                                        update(roster.copy(majorTraces = mt))
                                    }.padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(if (on) Accent else AppBorder),
                                        contentAlignment = Alignment.Center
                                    ) { if (on) Text("✓", color = Color.White, fontSize = 10.sp) }
                                    Spacer(Modifier.width(8.dp))
                                    Text(info?.name ?: "大行迹 ${i + 1}", color = TextPrimary, fontSize = 12.sp)
                                    Spacer(Modifier.width(6.dp))
                                    Text(info?.text?.lineSequence()?.firstOrNull()?.take(26) ?: "", color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (skillList.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("技能等级（战技点/终结技等级记录，供后续伤害试算）", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            for (sk in skillList) {
                                val cur = roster.skills[sk.key] ?: 1
                                val maxLv = if (sk.key == "basic") 10 else 15
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${sk.label} ${sk.name}", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    TinyBtn("−", if (cur > 1) TextPrimary else Dim) {
                                        if (cur > 1) update(roster.copy(skills = roster.skills + (sk.key to cur - 1)))
                                    }
                                    Text("$cur", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.width(22.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    TinyBtn("+", if (cur < maxLv) TextPrimary else Dim) {
                                        if (cur < maxLv) update(roster.copy(skills = roster.skills + (sk.key to cur + 1)))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { editTraces = false }) { Text("完成", color = Accent) } }
            )
        }

        // ---- 保存配装方案 ----
        if (editBuild) {
            var bname by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { editBuild = false },
                title = { Text("保存当前配装") },
                text = {
                    Column {
                        androidx.compose.material3.OutlinedTextField(
                            value = bname,
                            onValueChange = { if (it.length <= 12) bname = it },
                            singleLine = true,
                            placeholder = { Text("方案名称（例如：混沌 0T / 虚构）", fontSize = 13.sp) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("将保存当前的等级、星魂、光锥、遗器、行迹与技能等级。", color = TextSecondary, fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val nm = bname.trim().ifBlank { "配装 ${roster.builds.size + 1}" }
                        val id = java.util.UUID.randomUUID().toString().take(8)
                        update(roster.copy(builds = roster.builds + roster.toBuild(id, nm)))
                        editBuild = false
                    }) { Text("保存", color = Accent) }
                },
                dismissButton = { TextButton(onClick = { editBuild = false }) { Text("取消", color = TextSecondary) } }
            )
        }

        // ---- 光锥选择 ----
        if (pickCone) {
            LightconePickDialog(
                ownerPath = ch.path,
                currentId = roster.lightcone?.id,
                onDismiss = { pickCone = false },
                onPick = { coneId ->
                    val cone = if (coneId == null) null
                    else RosterLightcone(coneId, 80, 6, roster.lightcone?.takeIf { it.id == coneId }?.superimpose ?: 1)
                    store.setCharacterCone(charId, cone)
                    rc = store.get(charId)
                    pickCone = false
                }
            )
        }

        // ---- 光锥等级 / 叠影 ----
        if (editCone && roster.lightcone != null) {
            val cur = roster.lightcone
            var clv by remember { mutableStateOf(cur.level.toFloat()) }
            var sup by remember { mutableStateOf(cur.superimpose) }
            AlertDialog(
                onDismissRequest = { editCone = false },
                title = { Text("光锥练度") },
                text = {
                    Column {
                        Text("等级 Lv.${clv.toInt()} · 晋阶 ${defaultPromotion(clv.toInt())}", color = TextPrimary, fontSize = 14.sp)
                        Slider(value = clv, onValueChange = { clv = it }, valueRange = 1f..80f, steps = 78)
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
                                ) {
                                    Text("$s", color = if (s == sup) Color.White else TextPrimary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val level = clv.toInt().coerceIn(1, 80)
                        store.setCharacterCone(charId, cur.copy(level = level, promotion = defaultPromotion(level), superimpose = sup))
                        rc = store.get(charId)
                        editCone = false
                    }) { Text("确定", color = Accent) }
                },
                dismissButton = { TextButton(onClick = { editCone = false }) { Text("取消", color = TextSecondary) } }
            )
        }

        // ---- 遗器槽位编辑 ----
        editSlot?.let { slot ->
            RelicSlotDialog(
                slot = slot,
                current = roster.relics[slot],
                onDismiss = { editSlot = null },
                onSave = { newRelic ->
                    store.setCharacterRelic(charId, slot, newRelic)
                    rc = store.get(charId)
                }
            )
        }

        // ---- 属性来源明细 ----
        statDetail?.let { stat ->
            if (panel != null) {
                val entry = panel[stat]
                AlertDialog(
                    onDismissRequest = { statDetail = null },
                    title = { Text(HsrStats.NAMES[stat] ?: stat) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            SourceLine("基础值", panel.format(stat, entry.base))
                            if (entry.sources.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                for (s in entry.sources) {
                                    val v = if (stat in HsrStats.FLOORED) String.format(java.util.Locale.US, "%.1f", s.value)
                                    else String.format(java.util.Locale.US, "%.1f%%", s.value * 100)
                                    SourceLine(s.label, "+$v")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            SourceLine("合计", panel.display(stat))
                            if (stat in roster.customStats) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "✦ 已使用 Lv.999 自定义数值（点下方「清除自定义」恢复计算值）",
                                    color = Gold, fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            val isPct = stat !in HsrStats.FLOORED
                            var customText by remember(stat, roster.customStats[stat]) {
                                mutableStateOf(
                                    roster.customStats[stat]?.let { v ->
                                        if (isPct) String.format(java.util.Locale.US, "%.1f", v * 100) else v.toLong().toString()
                                    } ?: ""
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = customText,
                                    onValueChange = { s -> if (s.length <= 10 && s.all { it.isDigit() || it == '.' }) customText = s },
                                    singleLine = true,
                                    placeholder = { Text(if (isPct) "自定义总值 %（Lv.999）" else "自定义总值（Lv.999）", fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(4.dp))
                                TextButton(onClick = {
                                    val v = customText.toDoubleOrNull()
                                    if (v != null) {
                                        val stored = if (isPct) v / 100.0 else v
                                        update(roster.copy(customStats = roster.customStats + (stat to stored)))
                                        statDetail = null
                                    }
                                }) { Text("应用", color = Accent) }
                            }
                            if (stat in roster.customStats) {
                                Text(
                                    "清除自定义", color = Danger, fontSize = 12.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                                        update(roster.copy(customStats = roster.customStats - stat))
                                        statDetail = null
                                    }.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { statDetail = null }) { Text("关闭", color = Accent) } }
                )
            }
        }

        // ---- 删除确认 ----
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("移除角色") },
                text = { Text("从角色仓库里移除「${ch.name}」？") },
                confirmButton = {
                    TextButton(onClick = {
                        store.remove(charId)
                        confirmDelete = false
                        onBack()
                    }) { Text("移除", color = Danger) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消", color = TextSecondary) } }
            )
        }
    }
}

/** 开拓者按性别标注显示（原版 trailblazer male/female；仅影响显示名） */
private fun displayName(ch: HsrCharacter, trailblazer: String): String =
    if (ch.name == "开拓者") "开拓者（${if (trailblazer == "male") "男" else "女"}）·${ch.pathName}" else ch.name

@Composable
private fun SectionHeader(title: String) {
    Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun TinyBtn(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text, color = color, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun ConfigRow(label: String, value: String, iconPath: String = "", onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.width(74.dp))
        if (iconPath.isNotBlank()) {
            WikiIcon(
                path = iconPath,
                width = 34.dp, height = 34.dp,
                placeholderText = label.take(1),
                shape = RoundedCornerShape(8.dp),
                fit = true
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(value, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(AppBorder))
}

@Composable
private fun SourceLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatGrid(panel: PanelResult, custom: Set<String> = emptySet(), onStat: (String) -> Unit) {
    // 核心属性始终显示；其余属性有值时显示
    val shown = ArrayList<String>()
    for (s in HsrStats.CORE) shown += s
    for (s in HsrStats.ORDER) {
        if (s !in shown && panel.total(s) > 0.0001) shown += s
    }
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
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onStat(stat) }
                            .padding(vertical = 8.dp, horizontal = 10.dp)
                    ) {
                        Text((if (stat in custom) "✦ " else "") + (HsrStats.NAMES[stat] ?: stat), color = if (stat in custom) Gold else TextSecondary, fontSize = 11.sp)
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

// ---------------- 角色选择弹窗 ----------------

@Composable
private fun CharacterPickDialog(
    title: String,
    trailblazer: String = "female",
    onDismiss: () -> Unit,
    onPick: (HsrCharacter) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val all = remember {
        HsrData.characterList.sortedWith(compareBy<HsrCharacter> { it.releaseOrder }.thenBy { it.name })
    }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) all else all.filter { it.name.lowercase().contains(q) || it.pathName.contains(q) || it.elementName.contains(q) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索角色名 / 命途 / 属性")
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(380.dp)) {
                    items(filtered, key = { it.id }) { ch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(ch) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = HsrData.characterIconPath(id = ch.id, name = ch.name),
                                width = 34.dp, height = 34.dp,
                                placeholderText = displayName(ch, trailblazer),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(displayName(ch, trailblazer), color = TextPrimary, fontSize = 14.sp)
                                Text("${ch.rarity}★ ${ch.pathName} · ${ch.elementName}", color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) } }
    )
}

// ---------------- 光锥选择弹窗 ----------------

@Composable
private fun LightconePickDialog(
    ownerPath: String,
    currentId: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var sameOnly by remember { mutableStateOf(false) }
    val all = remember {
        HsrData.lightconeList.sortedWith(
            compareByDescending<HsrLightcone> { it.path == ownerPath }
                .thenByDescending { it.rarity }
                .thenByDescending { it.releaseOrder }
        )
    }
    val filtered = remember(query, sameOnly) {
        val q = query.trim().lowercase()
        all.filter { lc ->
            (!sameOnly || lc.path == ownerPath) &&
                (q.isEmpty() || lc.name.lowercase().contains(q) || lc.pathName.contains(q))
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择光锥") },
        text = {
            Column {
                SearchField(value = query, onValueChange = { query = it }, placeholder = "搜索光锥名 / 命途")
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (sameOnly) "仅同命途" else "全部光锥",
                        color = if (sameOnly) Accent else TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { sameOnly = !sameOnly }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    if (currentId != null) {
                        Text(
                            "卸下光锥", color = Danger, fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onPick(null) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                LazyColumn(Modifier.height(380.dp)) {
                    items(filtered, key = { it.id }) { lc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(lc.id) }
                                .padding(vertical = 8.dp),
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
                                Text(
                                    "${lc.rarity}★ ${lc.pathName}" + if (lc.path == ownerPath) " · 命途匹配" else "",
                                    color = if (lc.path == ownerPath) Accent else TextSecondary, fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) } }
    )
}
