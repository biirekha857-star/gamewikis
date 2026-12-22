package com.gameshelper.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.gameshelper.app.ui.components.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.components.WikiIcon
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
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiRepository
import org.json.JSONArray
import org.json.JSONObject

private data class OdysseyDifficulty(val label: String, val teams: Int, val stageCount: Int)

private val ODYSSEY_DIFFICULTIES = listOf(
    OdysseyDifficulty("2 队 · 4 幕", 2, 4),
    OdysseyDifficulty("3 队 · 6 幕", 3, 6),
    OdysseyDifficulty("4 队 · 8 幕", 4, 8),
    OdysseyDifficulty("6 队 · 12 幕", 6, 12)
)

private val ODYSSEY_ELEMENTS = listOf(
    "Imaginary" to "虚数", "Physical" to "物理", "Fire" to "火", "Ice" to "冰",
    "Thunder" to "雷", "Wind" to "风", "Quantum" to "量子"
)

private val ODYSSEY_PATHS = listOf(
    "Rogue" to "巡猎", "Warrior" to "毁灭", "Mage" to "智识", "Shaman" to "同谐",
    "Priest" to "丰饶", "Warlock" to "虚无", "Knight" to "存护", "Memory" to "记忆", "Elation" to "欢愉"
)

/** 原版「畅行旅伴」不占属性/命途限制；这里是当期默认 4 位 */
private val ODYSSEY_SPECIAL_IDS = listOf("1506", "1504", "1315", "1317")
private const val ODYSSEY_DEFAULT_USES = 2
private const val ODYSSEY_PREF = "hsr_odyssey_planner"

@Composable
fun OdysseyScreen(
    repo: WikiRepository,
    rosterStore: RosterStore,
    onOpenAxis: (List<String>) -> Unit,
    onBack: () -> Unit
) {
    HsrReady2 {
        val ctx = LocalContext.current
        val prefs = remember { ctx.getSharedPreferences(ODYSSEY_PREF, Context.MODE_PRIVATE) }
        val clip = LocalClipboardManager.current

        var diffIdx by remember { mutableStateOf(prefs.getInt("diff", 3).coerceIn(0, ODYSSEY_DIFFICULTIES.lastIndex)) }
        val diff = ODYSSEY_DIFFICULTIES[diffIdx]
        val poolTarget = diff.teams * 4
        val stageCount = diff.stageCount

        val pool = remember {
            mutableStateListOf<String>().also { it.addAll(readStringList(prefs.getString("pool", null))) }
        }
        val stageSlots = remember {
            mutableStateListOf<List<String?>>().also { list ->
                val saved = readStages(prefs.getString("stages", null))
                for (i in 0 until stageCount) list.add(saved.getOrNull(i) ?: List(4) { null })
            }
        }
        val notes = remember {
            mutableStateListOf<String>().also { list ->
                val saved = readStringList(prefs.getString("notes", null))
                for (i in 0 until stageCount) list.add(saved.getOrNull(i) ?: "")
            }
        }
        val buffs = remember {
            mutableStateListOf<List<String>>().also { list ->
                val saved = readBuffs(prefs.getString("buffs", null))
                for (i in 0 until stageCount) list.add(saved.getOrNull(i) ?: listOf("", ""))
            }
        }
        var banElement by remember { mutableStateOf(prefs.getString("banEl", "Imaginary") ?: "Imaginary") }
        var banPath by remember { mutableStateOf(prefs.getString("banPath", "Rogue") ?: "Rogue") }
        var curStage by remember { mutableStateOf(0) }
        var pickPool by remember { mutableStateOf(false) }
        var slotPick by remember { mutableStateOf<Int?>(null) }
        var hint by remember { mutableStateOf<String?>(null) }
        var showRule by remember { mutableStateOf(true) }

        fun persist() {
            val o = JSONObject()
            o.put("diff", diffIdx)
            o.put("banEl", banElement)
            o.put("banPath", banPath)
            o.put("pool", JSONArray(pool.toList()))
            val sa = JSONArray()
            for (st in stageSlots) sa.put(JSONArray(st.map { it ?: JSONObject.NULL }))
            o.put("stages", sa)
            o.put("notes", JSONArray(notes.toList()))
            val ba = JSONArray()
            for (b in buffs) ba.put(JSONArray(b))
            o.put("buffs", ba)
            prefs.edit().putString("state", null).apply()
            // 分字段写入，便于读取失败时逐项回退
            prefs.edit()
                .putInt("diff", diffIdx)
                .putString("banEl", banElement)
                .putString("banPath", banPath)
                .putString("pool", JSONArray(pool.toList()).toString())
                .putString("stages", sa.toString())
                .putString("notes", JSONArray(notes.toList()).toString())
                .putString("buffs", ba.toString())
                .apply()
        }

        fun isSpecial(id: String) = id in ODYSSEY_SPECIAL_IDS

        fun banned(ch: com.gameshelper.app.hsr.HsrCharacter): Boolean {
            if (isSpecial(ch.id)) return false
            return (banElement.isNotBlank() && ch.element == banElement) ||
                (banPath.isNotBlank() && ch.path == banPath)
        }

        fun usageOf(id: String): Int = stageSlots.sumOf { st -> st.count { it == id } }

        fun resizeForDifficulty(idx: Int) {
            val nd = ODYSSEY_DIFFICULTIES[idx]
            diffIdx = idx
            while (pool.size > nd.teams * 4) pool.removeAt(pool.size - 1)
            val oldStages = stageSlots.toList()
            val oldNotes = notes.toList()
            val oldBuffs = buffs.toList()
            stageSlots.clear(); notes.clear(); buffs.clear()
            for (i in 0 until nd.stageCount) {
                stageSlots.add(oldStages.getOrNull(i) ?: List(4) { null })
                notes.add(oldNotes.getOrNull(i) ?: "")
                buffs.add(oldBuffs.getOrNull(i) ?: listOf("", ""))
            }
            curStage = curStage.coerceIn(0, nd.stageCount - 1)
            persist()
        }

        fun autoFill() {
            if (pool.isEmpty()) {
                hint = "请先在「出战池」里选人"
                return
            }
            val chars = pool.mapNotNull { HsrData.character(it) }.filter { !banned(it) }
            if (chars.isEmpty()) {
                hint = "出战池里没有符合当期规则的角色"
                return
            }
            val used = HashMap<String, Int>()
            val next = ArrayList<List<String?>>()
            var cursor = 0
            for (si in 0 until stageCount) {
                val slots = MutableList<String?>(4) { null }
                for (slot in 0..3) {
                    var picked: String? = null
                    for (k in chars.indices) {
                        val ch = chars[(cursor + k) % chars.size]
                        if ((used[ch.id] ?: 0) < ODYSSEY_DEFAULT_USES && ch.id !in slots) {
                            picked = ch.id
                            cursor = (cursor + k + 1) % chars.size
                            break
                        }
                    }
                    if (picked != null) {
                        slots[slot] = picked
                        used[picked] = (used[picked] ?: 0) + 1
                    }
                }
                next.add(slots)
            }
            stageSlots.clear(); stageSlots.addAll(next)
            hint = "已按可用精力自动填入各幕"
            persist()
        }

        Column(Modifier.fillMaxSize().background(AppBg)) {
            ScreenTopBar("我见奇旅", onBack = onBack, trailing = {
                TextButton(onClick = {
                    val sb = StringBuilder("我见奇旅配队（${diff.label}）\n")
                    for (si in 0 until stageCount) {
                        val names = stageSlots[si].map { id -> id?.let { HsrData.character(it)?.name ?: it } ?: "空位" }
                        sb.append("第 ${si + 1} 幕：").append(names.joinToString(" / "))
                        if (notes[si].isNotBlank()) sb.append("  （").append(notes[si]).append("）")
                        sb.append('\n')
                    }
                    clip.setText(AnnotatedString(sb.toString()))
                    hint = "配队摘要已复制"
                }) { Text("复制摘要", color = Accent, fontSize = 13.sp) }
            })

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .pagePadding()
                    .padding(bottom = 24.dp)
            ) {
                PageHeading("EVERNIGHT ODYSSEY", "我见奇旅", "选出战池并逐幕安排四人队伍，配好后可带到行动轴。")
                Spacer(Modifier.height(14.dp))
                // 规则与难度
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("当期规则与难度", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(
                        if (showRule) "收起" else "展开",
                        color = Accent, fontSize = 12.sp,
                        modifier = Modifier.clickable { showRule = !showRule }.padding(4.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((i, d) in ODYSSEY_DIFFICULTIES.withIndex()) {
                        FilterTab(d.label, i == diffIdx) { resizeForDifficulty(i) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "出战池上限 $poolTarget 人（每队 4 人）· 共 $stageCount 幕 · 每人基础精力 $ODYSSEY_DEFAULT_USES 次 · 最多借 1 位好友助战",
                    color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp
                )
                if (showRule) {
                    Spacer(Modifier.height(6.dp))
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppSurface)
                            .border(1.dp, AppBorder, RoundedCornerShape(14.dp)).padding(12.dp)
                    ) {
                        Text("禁用属性", color = TextSecondary, fontSize = 11.sp)
                        Spacer(Modifier.height(3.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            FilterTab("不限", banElement.isBlank()) { banElement = ""; persist() }
                            for ((id, label) in ODYSSEY_ELEMENTS) {
                                FilterTab(label, banElement == id) { banElement = id; persist() }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text("禁用命途", color = TextSecondary, fontSize = 11.sp)
                        Spacer(Modifier.height(3.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            FilterTab("不限", banPath.isBlank()) { banPath = ""; persist() }
                            for ((id, label) in ODYSSEY_PATHS) {
                                FilterTab(label, banPath == id) { banPath = id; persist() }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "「畅行旅伴」不受属性与命途限制；试用角色：${ODYSSEY_SPECIAL_IDS.joinToString("、") { HsrData.character(it)?.name ?: it }}",
                            color = Dim, fontSize = 10.sp, lineHeight = 15.sp
                        )
                    }
                }

                // 出战池
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("出战池", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(6.dp))
                    Text("${pool.size} / $poolTarget", color = if (pool.size > poolTarget) Danger else TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    SmallAction("选人") { pickPool = true }
                    Spacer(Modifier.width(6.dp))
                    SmallAction("一键填满") {
                        val all = HsrData.characters.values.sortedBy { it.releaseOrder }
                        for (ch in all) {
                            if (pool.size >= poolTarget) break
                            if (ch.id in pool || banned(ch)) continue
                            pool.add(ch.id)
                        }
                        persist()
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (pool.isEmpty()) {
                    Text("还没有选出战角色。点「选人」或「一键填满」从角色库加入（未导入角色按默认面板估算）。", color = Dim, fontSize = 12.sp, lineHeight = 18.sp)
                } else {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (id in pool.toList()) {
                            val ch = HsrData.character(id)
                            val left = (ODYSSEY_DEFAULT_USES - usageOf(id)).coerceAtLeast(0)
                            val bad = ch != null && banned(ch)
                            Column(
                                Modifier.width(62.dp).clip(RoundedCornerShape(9.dp)).background(AppSurfaceHi)
                                    .border(1.dp, if (bad) Danger else AppBorder, RoundedCornerShape(9.dp))
                                    .clickable {
                                        pool.remove(id)
                                        for (si in stageSlots.indices) stageSlots[si] = stageSlots[si].map { if (it == id) null else it }
                                        persist()
                                    }
                                    .padding(vertical = 6.dp, horizontal = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                WikiIcon(
                                    path = HsrData.characterIconPath(id = id, name = ch?.name),
                                    width = 34.dp, height = 34.dp,
                                    placeholderText = ch?.name ?: id,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(ch?.name ?: id, color = TextPrimary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when {
                                        bad -> "规则禁用"
                                        else -> "余 $left 次"
                                    },
                                    color = if (bad || left == 0) Danger else TextSecondary, fontSize = 9.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("点角色头像可移出出战池；移出会同时清除各幕站位。", color = Dim, fontSize = 10.sp)
                }

                // 逐幕规划
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("逐幕规划", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    SmallAction("清空全部") {
                        for (i in stageSlots.indices) stageSlots[i] = List(4) { null }
                        for (i in notes.indices) notes[i] = ""
                        for (i in buffs.indices) buffs[i] = listOf("", "")
                        hint = "已清空全部编队与备注"
                        persist()
                    }
                    Spacer(Modifier.width(6.dp))
                    SmallAction("一键配队") { autoFill() }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (si in 0 until stageCount) {
                        val filled = stageSlots[si].count { it != null }
                        FilterTab("第${si + 1}幕 $filled/4", si == curStage) { curStage = si }
                    }
                }

                hint?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Accent, fontSize = 12.sp)
                }

                Spacer(Modifier.height(8.dp))
                val si = curStage.coerceIn(0, stageCount - 1)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppSurfaceHi)
                        .border(1.dp, AppBorder, RoundedCornerShape(12.dp)).padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("第 ${si + 1} 幕", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Text("4 人队伍", color = TextSecondary, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        SmallAction("清空本幕") {
                            stageSlots[si] = List(4) { null }
                            persist()
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (slot in 0..3) {
                            val id = stageSlots[si].getOrNull(slot)
                            val ch = id?.let { HsrData.character(it) }
                            val bad = ch != null && banned(ch)
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(AppSurface)
                                    .border(1.dp, if (bad) Danger else AppBorder, RoundedCornerShape(9.dp))
                                    .clickable { slotPick = slot }
                                    .padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                WikiIcon(
                                    path = HsrData.characterIconPath(id = id, name = ch?.name),
                                    width = 38.dp, height = 38.dp,
                                    placeholderText = ch?.name ?: "${slot + 1}号位",
                                    shape = RoundedCornerShape(9.dp)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    ch?.name ?: "${slot + 1}号位",
                                    color = if (ch != null) TextPrimary else Dim, fontSize = 10.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                if (bad) Text("规则禁用", color = Danger, fontSize = 9.sp)
                                else if (id != null) {
                                    val used = usageOf(id)
                                    Text("已用 $used / $ODYSSEY_DEFAULT_USES", color = TextSecondary, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("本幕备注", color = TextSecondary, fontSize = 11.sp)
                    Spacer(Modifier.height(3.dp))
                    OutlinedTextField(
                        value = notes.getOrElse(si) { "" },
                        onValueChange = { v -> if (notes.size > si) { notes[si] = v.take(60); persist() } },
                        singleLine = true,
                        placeholder = { Text("本幕备注（可选）", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("幕间增益（2 个，不计入试算）", color = TextSecondary, fontSize = 11.sp)
                    val b = buffs.getOrElse(si) { listOf("", "") }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (bi in 0..1) {
                            OutlinedTextField(
                                value = b.getOrElse(bi) { "" },
                                onValueChange = { v ->
                                    if (buffs.size > si) {
                                        val nb = buffs[si].toMutableList()
                                        while (nb.size < 2) nb.add("")
                                        nb[bi] = v.take(24)
                                        buffs[si] = nb
                                        persist()
                                    }
                                },
                                singleLine = true,
                                placeholder = { Text("增益 ${bi + 1}", fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val ids = stageSlots[si].filterNotNull()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallAction("带到行动轴", enabled = ids.isNotEmpty()) {
                            onOpenAxis(ids)
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "已选 ${ids.size}/4 人 · 可用精力 ${ids.mapNotNull { id -> HsrData.character(id) }.distinctBy { it.id }.size}",
                            color = TextSecondary, fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // 出战池选人
        if (pickPool) {
            val poolChars = HsrData.characters.values.sortedBy { it.releaseOrder }
            AlertDialog(
                onDismissRequest = { pickPool = false },
                title = { Text("选择出战池角色") },
                text = { OdysseyCharListDialog(poolChars, banned = { banned(it) }, exclude = pool.toSet(), usageLabel = { id -> "已在池中" }) { ch ->
                    if (pool.size >= poolTarget) hint = "出战池已满（上限 $poolTarget 人）"
                    else {
                        pool.add(ch.id); persist()
                    }
                } },
                confirmButton = { TextButton(onClick = { pickPool = false }) { Text("完成", color = Accent) } }
            )
        }

        // 幕内选人
        slotPick?.let { slot ->
            val si = curStage.coerceIn(0, stageCount - 1)
            val currentStage = stageSlots[si]
            val poolChars = pool.mapNotNull { HsrData.character(it) }
            AlertDialog(
                onDismissRequest = { slotPick = null },
                title = { Text("第 ${si + 1} 幕 · ${slot + 1} 号位") },
                text = {
                    Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                stageSlots[si] = currentStage.mapIndexed { i, v -> if (i == slot) null else v }
                                persist(); slotPick = null
                            }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) { Text("空位（清空）", color = Dim, fontSize = 13.sp) }
                        if (poolChars.isEmpty()) {
                            Text("出战池为空，请先在「选人」里选择角色。", color = TextSecondary, fontSize = 12.sp)
                        }
                        for (ch in poolChars) {
                            val inStage = currentStage.count { it == ch.id }
                            val onOtherSlot = currentStage.getOrNull(slot) == ch.id
                            val used = usageOf(ch.id)
                            val left = ODYSSEY_DEFAULT_USES - used
                            val blockedReason = when {
                                banned(ch) -> "规则禁用"
                                inStage > 0 && !onOtherSlot -> "本幕已上阵"
                                left <= 0 && !onOtherSlot -> "精力已用完"
                                else -> null
                            }
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .background(if (onOtherSlot) AccentSoft else Color.Transparent)
                                    .clickable(enabled = blockedReason == null) {
                                        val next = currentStage.toMutableList()
                                        next[slot] = ch.id
                                        stageSlots[si] = next
                                        persist(); slotPick = null
                                    }
                                    .padding(horizontal = 6.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                WikiIcon(
                                    path = HsrData.characterIconPath(id = ch.id, name = ch.name),
                                    width = 32.dp, height = 32.dp,
                                    placeholderText = ch.name,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ch.name, color = if (blockedReason == null) TextPrimary else Dim, fontSize = 13.sp)
                                    Text("${ch.elementName} · ${ch.pathName} · 余 $left 次", color = TextSecondary, fontSize = 10.sp)
                                }
                                val reason = blockedReason
                                if (reason != null) {
                                    Text(reason, color = Danger, fontSize = 10.sp)
                                } else if (onOtherSlot) {
                                    Text("当前", color = Accent, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { slotPick = null }) { Text("取消", color = TextSecondary) } }
            )
        }
    }
}

@Composable
private fun SmallAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label, color = if (enabled) Accent else Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(7.dp))
            .background(Accent.copy(alpha = 0.07f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    )
}

@Composable
private fun OdysseyCharListDialog(
    chars: List<com.gameshelper.app.hsr.HsrCharacter>,
    banned: (com.gameshelper.app.hsr.HsrCharacter) -> Boolean,
    exclude: Set<String>,
    usageLabel: (String) -> String,
    onPick: (com.gameshelper.app.hsr.HsrCharacter) -> Unit
) {
    var q by remember { mutableStateOf("") }
    var onlyEligible by remember { mutableStateOf(true) }
    Column(Modifier.heightIn(max = 430.dp)) {
        OutlinedTextField(
            value = q, onValueChange = { q = it }, singleLine = true,
            placeholder = { Text("搜索角色名、属性或命途", fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterTab("仅符合规则", onlyEligible) { onlyEligible = !onlyEligible }
            Text("共 ${chars.count { (!onlyEligible || !banned(it)) && (q.isBlank() || it.name.contains(q, true) || it.elementName.contains(q, true) || it.pathName.contains(q, true)) }} 名", color = Dim, fontSize = 10.sp)
        }
        Spacer(Modifier.height(4.dp))
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            for (ch in chars) {
                if (onlyEligible && banned(ch)) continue
                if (q.isNotBlank() && !(ch.name.contains(q, true) || ch.elementName.contains(q, true) || ch.pathName.contains(q, true))) continue
                val already = ch.id in exclude
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !already) { onPick(ch) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WikiIcon(
                        path = HsrData.characterIconPath(id = ch.id, name = ch.name),
                        width = 40.dp, height = 40.dp,
                        placeholderText = ch.name,
                        shape = RoundedCornerShape(9.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ch.name, color = if (already) Dim else TextPrimary, fontSize = 13.sp)
                        Text("${ch.elementName} · ${ch.pathName} · ${ch.rarity}★", color = TextSecondary, fontSize = 10.sp)
                    }
                    if (already) Text(usageLabel(ch.id), color = Dim, fontSize = 10.sp)
                }
            }
        }
    }
}

private fun readStringList(s: String?): List<String> {
    if (s.isNullOrBlank()) return emptyList()
    return runCatching {
        val a = JSONArray(s)
        (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
    }.getOrElse { emptyList() }
}

private fun readStages(s: String?): List<List<String?>> {
    if (s.isNullOrBlank()) return emptyList()
    return runCatching {
        val a = JSONArray(s)
        (0 until a.length()).map { i ->
            val row = a.optJSONArray(i) ?: JSONArray()
            List(4) { j -> row.optString(j).takeIf { it.isNotBlank() && it != "null" } }
        }
    }.getOrElse { emptyList() }
}

private fun readBuffs(s: String?): List<List<String>> {
    if (s.isNullOrBlank()) return emptyList()
    return runCatching {
        val a = JSONArray(s)
        (0 until a.length()).map { i ->
            val row = a.optJSONArray(i) ?: JSONArray()
            List(2) { j -> row.optString(j) }
        }
    }.getOrElse { emptyList() }
}
