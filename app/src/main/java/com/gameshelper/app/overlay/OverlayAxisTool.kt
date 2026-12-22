package com.gameshelper.app.overlay

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.ActKind
import com.gameshelper.app.hsr.AxisEngine
import com.gameshelper.app.hsr.AxisEnemy
import com.gameshelper.app.hsr.AxisEvent
import com.gameshelper.app.hsr.AxisMember
import com.gameshelper.app.hsr.AxisSaveStore
import com.gameshelper.app.hsr.AxisSim
import com.gameshelper.app.hsr.DamageCalc
import com.gameshelper.app.hsr.EnemyDb
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrMode
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStage
import com.gameshelper.app.hsr.HsrTeam
import com.gameshelper.app.hsr.PanelResult
import com.gameshelper.app.hsr.RosterCharacter
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.SavedAxis
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.hsr.WaveBattle
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiRepository
import kotlinx.coroutines.withContext
import java.util.Locale

private val MemColors = listOf(Accent, Gold, Color(0xFF7C3AED), Color(0xFF059669))
private const val ManualTeamId = "__manual__"

private fun OvInk() = TextPrimary
private fun OvSub() = TextSecondary

private fun ovModes(): List<HsrMode> = HsrData.modes.ifEmpty {
    listOf(
        HsrMode("moc", "混沌回忆", "混沌", 150.0, 100.0, 3),
        HsrMode("xugou", "虚构叙事", "虚构", 150.0, 100.0, 3),
        HsrMode("mori", "末日幻影", "末日", 150.0, 100.0, 4)
    )
}

/** 悬浮窗编队编辑状态（与 App 行动轴尽量一致） */
private class OvTeamState(
    val roster: RosterStore,
    val teams: TeamStore,
    initialMemberIds: List<String> = emptyList()
) {
    val manualSlots = mutableStateListOf<String?>()
    var teamId by mutableStateOf(
        if (initialMemberIds.isNotEmpty()) ManualTeamId
        else teams.activeTeamId ?: teams.teams.firstOrNull()?.id
    )
    var ver by mutableStateOf(0)
    var page by mutableStateOf("") // "" / team / slot / build / manual / new
    var slotIdx by mutableStateOf(0)

    init {
        manualSlots.addAll(initialMemberIds.take(4))
        while (manualSlots.size < 4) manualSlots.add(null)
    }

    fun touch() { ver++ }

    val manualTeam: HsrTeam?
        get() = if (manualSlots.any { it != null }) HsrTeam(
            ManualTeamId, "手动队伍", manualSlots.toList(), listOf(null, null, null, null)
        ) else null

    val team: HsrTeam?
        get() {
            ver // 订阅变更
            return if (teamId == ManualTeamId) manualTeam else teams.teams.firstOrNull { it.id == teamId }
        }

    fun setSlot(idx: Int, id: String?) {
        if (teamId == ManualTeamId) { manualSlots[idx] = id; touch(); return }
        val cur = team
        if (cur == null) {
            val slots = MutableList<String?>(4) { null }
            slots[idx] = id
            val created = teams.addTeam("编队 ${teams.teams.size + 1}", slots)
            teamId = created.id
            touch()
            return
        }
        val slots = cur.slots.toMutableList().also { it[idx] = id }
        val builds = cur.builds.toMutableList().also { while (it.size < 4) it.add(null) }
        if (id == null) builds[idx] = null
        teams.updateTeam(cur.copy(slots = slots, builds = builds))
        touch()
    }

    fun setBuild(idx: Int, buildId: String?) {
        val cur = team ?: return
        if (cur.id == ManualTeamId) return
        val builds = cur.builds.toMutableList().also { while (it.size < 4) it.add(null) }
        builds[idx] = buildId
        teams.updateTeam(cur.copy(builds = builds))
        touch()
    }

    fun pickTeam(id: String) {
        teamId = id
        teams.setActive(id)
        touch()
    }

    fun createTeam(name: String) {
        val t = teams.addTeam(name.trim(), listOf(null, null, null, null))
        teamId = t.id
        touch()
    }

    fun confirmManualPick() {
        if (manualSlots.any { it != null }) {
            teamId = ManualTeamId
            touch()
        }
    }
}

/** 敌人配置（与 App 行动轴一致） */
private class OvEnemyState {
    var mode by mutableStateOf("none")
    var manualModeId by mutableStateOf("moc")
    var stageMode by mutableStateOf("moc")
    var stageId by mutableStateOf<String?>(null)
    var floorIdx by mutableStateOf(0)
    var halfIdx by mutableStateOf(0)
    var pickLevel by mutableStateOf(95)
    val picks = mutableStateListOf<Pair<String, Int>>()
    var dummyCount by mutableStateOf(1)
    var dummyLevel by mutableStateOf(95)
    var dummySpd by mutableStateOf(100.0)
    val customs = mutableStateListOf<AxisEnemy>()
    var version by mutableStateOf(0)

    fun touch() { version++ }

    fun selectStageMode(mk: String) {
        stageMode = mk
        val def = EnemyDb.defaultStageForMode(mk)
        if (def != null) { stageId = def.first.id; floorIdx = def.second } else { stageId = null; floorIdx = 0 }
        halfIdx = 0
        touch()
    }

    fun selectStage(mk: String, st: HsrStage) {
        stageMode = mk; stageId = st.id; floorIdx = 0; halfIdx = 0; touch()
    }

    fun stageDrivenModeId(): String? {
        if (mode != "stage") return null
        val id = stageId ?: return null
        val pair = EnemyDb.allStages.firstOrNull { it.second.id == id } ?: return null
        val (mk, stage) = pair
        val floorName = stage.floors.getOrNull(floorIdx)?.name ?: return null
        return when {
            mk == "peak" && floorName.contains("绝境") -> "yixiang_juejing"
            mk == "story" && (floorName.endsWith("其一") || floorName.endsWith("其二")) -> "xugou_five_rounds"
            mk == "moc" -> "moc"
            mk == "story" -> "xugou"
            mk == "boss" -> "mori"
            mk == "peak" -> "yixiang"
            else -> null
        }
    }

    fun enemyLabelAndWaves(): Triple<String, List<AxisEnemy>, List<List<AxisEnemy>>> {
        if (version < 0) return Triple("不模拟敌人", emptyList(), emptyList())
        return when (mode) {
            "stage" -> {
                val pair = stageId?.let { sid -> EnemyDb.allStages.firstOrNull { it.second.id == sid } }
                if (pair == null) Triple("选关卡 · 未选择", emptyList(), emptyList())
                else {
                    val (mk, stage) = pair
                    val floor = stage.floors.getOrNull(floorIdx) ?: stage.floors.firstOrNull()
                    if (floor == null) Triple("${EnemyDb.stageModeName(mk)} · ${stage.name}", emptyList(), emptyList())
                    else {
                        val hi = halfIdx.coerceIn(0, (floor.halves.size - 1).coerceAtLeast(0))
                        val waves = EnemyDb.stageWaves(floor, hi)
                        Triple("${EnemyDb.stageModeName(mk)} · ${floor.name}", waves.firstOrNull() ?: emptyList(), waves)
                    }
                }
            }
            "pick" -> {
                val es = picks.mapNotNull { (id, lv) -> EnemyDb.pickEnemy(id, lv) }
                Triple(if (es.isEmpty()) "自己挑怪 · 未选择" else "自选敌人 ×${es.size}", es, if (es.isEmpty()) emptyList() else listOf(es))
            }
            "custom" -> {
                val es = customs.toList()
                Triple(if (es.isEmpty()) "自定义敌人 · 未添加" else "自定义敌人 ×${es.size}", es, if (es.isEmpty()) emptyList() else listOf(es))
            }
            "dummy" -> {
                val cnt = dummyCount.coerceIn(1, 5)
                val es = List(cnt) { EnemyDb.dummyEnemy(dummyLevel, dummySpd) }
                Triple("木桩 ×$cnt", es, listOf(es))
            }
            else -> Triple("不模拟敌人", emptyList(), emptyList())
        }
    }

    fun resolve(): Resolved {
        val (label, enemies, waves) = enemyLabelAndWaves()
        return Resolved(label, enemies, waves)
    }

    data class Resolved(val label: String, val enemies: List<AxisEnemy>, val waves: List<List<AxisEnemy>>)
}

/** 行动轴内的 4 名成员 + 面板 */
private class OvAxisData(
    val members: List<AxisMember>,
    val panels: List<PanelResult?>
)

/** 悬浮窗完整行动轴：编队 / 模式 / 敌人 / 自动轴 / 手动排轴 / 改招 / 伤害 / 保存 / 配速 */
@Composable
fun OverlayAxisTool(repo: WikiRepository, maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { HsrData.ensure(ctx) }
            runCatching { EnemyDb.ensure(ctx) }
        }
        ready = true
    }
    // silence unused import warning
    if (!ready) {
        Text("数据加载中…", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        return
    }

    val roster = remember { RosterStore(ctx).also { it.load() } }
    val teams = remember { TeamStore(ctx).also { it.load() } }
    val saveStore = remember { AxisSaveStore(ctx).also { it.load() } }
    val editor = remember { OvTeamState(roster, teams) }
    val enemyState = remember { OvEnemyState() }

    var modeIdx by remember { mutableStateOf(0) }
    var tSel by remember { mutableStateOf(0) }
    var manualMode by remember { mutableStateOf(false) }
    var overrides by remember { mutableStateOf(mapOf<String, ActKind>()) }
    var targetOverrides by remember { mutableStateOf(mapOf<String, Int>()) }
    var page by remember { mutableStateOf("") } // "" 主 / pick 选人 / team 选队 / new 新建 / manual 手动选人 / enemy 敌人 / ov 改招 / report 伤害 / save 保存 / speed 配速

    val modes = remember { ovModes() }
    val mode = modes.getOrElse(modeIdx) { modes[0] }
    val derivedModeId = enemyState.stageDrivenModeId()
    val activeModeId = derivedModeId ?: enemyState.manualModeId
    val modeIdxEffective = modes.indexOfFirst { it.id == activeModeId }.let { if (it >= 0) it else 0 }
    val modeEff = modes.getOrElse(modeIdxEffective) { modes[0] }
    val tSafe = tSel.coerceIn(0, modeEff.maxT)

    val team = editor.team
    val pairs = remember(team, roster, editor.ver) { buildPairs(team, roster) }
    val members = pairs.map { it.first }
    val panels = remember(pairs) { pairs.map { runCatching { HsrPanel.compute(it.second) }.getOrNull() } }
    val enemyRes = enemyState.resolve()
    val enemies = enemyRes.enemies

    val events: List<AxisEvent> = remember(members, modeIdxEffective, tSafe, overrides, targetOverrides, enemyRes.waves, panels) {
        val maxAv = modeEff.totalAv(tSafe)
        val player = AxisEngine.buildAuto(members, modeEff, tSafe) { i, tn -> overrides["$i-$tn"] }
        val merged = WaveBattle.merge(
            player = player, waves = enemyRes.waves, panels = panels, members = members,
            mode = modeEff, maxAv = maxAv,
            targetOf = { ev -> enemies.getOrNull(targetOverrides["${ev.memberIdx}-${ev.turnNo}"] ?: 0) ?: enemies.firstOrNull() }
        )
        val hasElation = members.any { it.pathName == "欢愉" }
        val extra = if (hasElation) AxisEngine.ahaEvents(modeEff, tSafe) else emptyList()
        if (extra.isEmpty()) merged else (merged + extra).sortedWith(compareBy<AxisEvent> { it.av }.thenBy { if (it.enemyIdx >= -2) 1 else 0 })
    }

    when (page) {
        "pick" -> OvSlotPicker(repo, roster, editor) { page = "" }
        "team" -> OvTeamPicker(teams, editor) { page = "" }
        "new" -> OvNewTeamPage(editor) { page = "" }
        "manual" -> OvManualPick(roster, editor) { page = "" }
        "enemy" -> OvEnemyPicker(enemyState) { page = "" }
        "ov" -> OvOverridePicker(members, enemies, overrides, targetOverrides, { page = "" }) { overrideAt ->
            overrides = overrideAt.ovs; targetOverrides = overrideAt.tgts; page = ""
        }
        "report" -> OvDamageReport(events, members, panels, enemies, targetOverrides, enemyRes.label) { page = "" }
        "save" -> OvSavePage(
            saveStore, editor, teams, modes, modeIdxEffective, tSafe, overrides, targetOverrides, members, events, modeEff,
            { page = "" }
        ) { name, mIdx, t, ovs, tgs, teamId, mids ->
            // 读取/套用保存的轴
            if (mids.isNotEmpty()) {
                editor.manualSlots.clear(); editor.manualSlots.addAll(mids.take(4))
                while (editor.manualSlots.size < 4) editor.manualSlots.add(null)
                editor.teamId = ManualTeamId; editor.touch()
            } else if (teamId != null) {
                editor.teamId = teamId; editor.touch()
            }
            modeIdx = mIdx
            tSel = t
            overrides = ovs
            targetOverrides = tgs
            page = ""
        }
        "speed" -> OvSpeedPage(members, modeEff) { page = "" }
        else -> {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight.coerceAtLeast(200.dp))
                    .verticalScroll(rememberScrollState())
            ) {
                // 顶部编队摘要
                OvTeamHeader(repo, roster, editor) { p -> page = p }
                // 模式 / T
                Column(Modifier.padding(horizontal = 12.dp)) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        modes.forEachIndexed { i, m ->
                            OvChip(m.shortName, i == modeIdxEffective) { modeIdx = i; enemyState.manualModeId = m.id; enemyState.touch() }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("轮次", color = OvSub(), fontSize = 11.sp)
                        for (t in 0..modeEff.maxT) {
                            OvChip("${t}T", t == tSafe) { tSel = t }
                        }
                        Text("总 ${AxisEngine.fmtAv(modeEff.totalAv(tSafe))} AV", color = Dim, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    // 敌人
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFFF3F4F6))
                            .clickable { page = "enemy" }.padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("敌人：${enemyRes.label}", color = OvInk(), fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (enemies.isNotEmpty()) Text("${enemies.size} 个", color = OvSub(), fontSize = 10.sp)
                        Spacer(Modifier.width(4.dp))
                        androidx.compose.material3.Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    // 自动轴 / 手动排轴
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OvTab("自动轴", !manualMode) { manualMode = false }
                        OvTab("手动排轴", manualMode) { manualMode = true }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                if (manualMode) {
                    OvManualAxis(repo, members, modeEff, overrides, targetOverrides, enemies, maxHeight - 200.dp)
                } else {
                    if (members.isEmpty()) {
                        Text("还没有可用的队伍：点上方编队选人。", color = OvSub(), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp))
                    } else {
                        OvAutoAxis(repo, members, panels, events, modeEff, tSafe, enemies, targetOverrides) { ev ->
                            page = "ov"
                        }
                    }
                }
                // 底部操作
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${events.size} 次行动", color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    OvMini("步骤", events.isNotEmpty()) { AxisStepOverlayService.start(ctx, buildAxisSteps(events, members)) }
                    OvMini("伤害", true) { page = "report" }
                    OvMini("保存", true) { page = "save" }
                    OvMini("配速", true) { page = "speed" }
                }
            }
        }
    }
}

private fun buildPairs(team: HsrTeam?, roster: RosterStore): List<Pair<AxisMember, RosterCharacter>> {
    if (team == null) return emptyList()
    val out = ArrayList<Pair<AxisMember, RosterCharacter>>()
    team.slots.forEachIndexed { i, cid ->
        if (cid == null) return@forEachIndexed
        val rc = roster.get(cid)
        val applied: RosterCharacter
        if (rc == null) {
            val def = HsrData.character(cid) ?: return@forEachIndexed
            applied = RosterCharacter(id = cid, level = 80, promotion = (def.promotions.size - 1).coerceAtLeast(0))
        } else {
            val b = team.builds.getOrNull(i)?.let { bid -> rc.builds.firstOrNull { it.id == bid } }
            applied = if (b != null) rc.applyBuild(b) else rc
        }
        val m = AxisEngine.memberOf(applied) ?: return@forEachIndexed
        out += m to applied
    }
    return out
}

@Composable
private fun OvTeamHeader(repo: WikiRepository, roster: RosterStore, editor: OvTeamState, onPage: (String) -> Unit) {
    val team = editor.team
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("编队", color = OvSub(), fontSize = 10.sp)
            Spacer(Modifier.width(4.dp))
            Text(team?.name ?: "未建立", color = OvInk(), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("切换", color = Accent, fontSize = 10.sp, modifier = Modifier.clickable { onPage("team") }.padding(horizontal = 4.dp))
            Text("新建", color = Accent, fontSize = 10.sp, modifier = Modifier.clickable { onPage("new") }.padding(horizontal = 4.dp))
            Text("手动", color = Accent, fontSize = 10.sp, modifier = Modifier.clickable { onPage("manual") }.padding(horizontal = 4.dp))
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0..3) {
                val cid = team?.slots?.getOrNull(i)
                val ch = cid?.let { HsrData.character(it) }
                val buildName = cid?.let { c -> team?.builds?.getOrNull(i)?.let { bid -> roster.get(c)?.builds?.firstOrNull { it.id == bid }?.name } }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(Color(0xFFF3F4F6))
                        .clickable { editor.slotIdx = i; onPage("pick") }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WikiIcon(
                        path = ch?.let { repo.characterIcon(it.name) } ?: "",
                        width = 26.dp, height = 26.dp, placeholderText = ch?.name ?: "空", shape = RoundedCornerShape(6.dp)
                    )
                    Text(ch?.name ?: "${i + 1}号位", color = if (ch != null) OvInk() else Dim, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(buildName ?: "配装", color = if (buildName != null) Accent else Dim, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Hairline()
    }
}

/** 自动轴列表 */
@Composable
private fun OvAutoAxis(
    repo: WikiRepository, members: List<AxisMember>, panels: List<PanelResult?>,
    events: List<AxisEvent>, mode: HsrMode, tSel: Int, enemies: List<AxisEnemy>,
    targetOverrides: Map<String, Int>, onRow: (AxisEvent) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
        var lastCycle = -1
        events.forEach { ev ->
            if (ev.cycle != lastCycle) {
                lastCycle = ev.cycle
                val start = if (ev.cycle == 0) 0.0 else mode.totalAv(ev.cycle - 1)
                Text(
                    "第 ${ev.cycle} 轮  ${AxisEngine.fmtAv(start)} ~ ${AxisEngine.fmtAv(mode.totalAv(ev.cycle))} AV",
                    color = OvSub(), fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp, bottom = 1.dp)
                )
            }
            val dmgText: String? = if (ev.enemyName != null) null else {
                val p = panels.getOrNull(ev.memberIdx)
                val m = members.getOrNull(ev.memberIdx)
                val target = enemies.getOrNull(targetOverrides["${ev.memberIdx}-${ev.turnNo}"] ?: 0) ?: enemies.firstOrNull()
                if (p != null && m != null && target != null) {
                    val lv = m.skillLevels[when (ev.kind) {
                        ActKind.BASIC -> "basic"; ActKind.SKILL -> "skill"; ActKind.ULT -> "ult"
                    }] ?: 1
                    val d = DamageCalc.expected(p, m.element, m.charId, m.level, ev.kind, lv, target)
                    if (d > 0.0) "≈" + String.format(Locale.US, "%,d", Math.round(d)) else null
                } else null
            }
            OvAxisRow(repo, members, ev, dmgText) { onRow(ev) }
        }
    }
}

@Composable
private fun OvAxisRow(repo: WikiRepository, members: List<AxisMember>, ev: AxisEvent, damageText: String? = null, onClick: (() -> Unit)? = null) {
    if (ev.enemyName != null) {
        val aha = ev.enemyIdx == -2
        val wave = ev.enemyIdx == -3
        val tint = when { aha -> Gold; wave -> Accent; else -> Color(0xFFDC2626) }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                .background(if (aha) Gold.copy(alpha = 0.08f) else if (wave) Accent.copy(alpha = 0.07f) else Color.Transparent)
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(AxisEngine.fmtAv(ev.av), color = OvSub(), fontSize = 10.sp, modifier = Modifier.width(40.dp))
            if (wave) Text("⇄", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            else if (ev.enemyIcon.isNotBlank()) WikiIcon(HsrData.assetPath(ev.enemyIcon), width = 18.dp, height = 18.dp, placeholderText = ev.enemyName?.take(1) ?: "敌", shape = RoundedCornerShape(4.dp))
            else Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(tint.copy(alpha = 0.75f)))
            Spacer(Modifier.width(5.dp))
            Text(ev.enemyName ?: "敌人", color = tint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!wave) Text(if (aha) "额外回合" else "敌方行动", color = Dim, fontSize = 9.sp)
        }
        return
    }
    val m = members.getOrNull(ev.memberIdx) ?: return
    val color = MemColors[ev.memberIdx % MemColors.size]
    val isUlt = ev.kind == ActKind.ULT
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
            .background(if (isUlt) Gold.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(enabled = onClick != null && !isUlt) { onClick?.invoke() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(AxisEngine.fmtAv(ev.av), color = OvSub(), fontSize = 10.sp, modifier = Modifier.width(40.dp))
        val ic = HsrData.character(m.charId)
        WikiIcon(ic?.let { repo.characterIcon(it.name) } ?: "", modifier = Modifier.border(1.dp, color, RoundedCornerShape(6.dp)), width = 20.dp, height = 20.dp, placeholderText = m.name, shape = RoundedCornerShape(6.dp))
        Spacer(Modifier.width(5.dp))
        Text(m.name, color = OvInk(), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(4.dp))
        Text(ev.kind.label, color = if (isUlt) Gold else OvSub(), fontSize = 10.sp)
        if (damageText != null) { Spacer(Modifier.width(4.dp)); Text(damageText, color = Gold, fontSize = 9.sp) }
        Spacer(Modifier.weight(1f))
        Text("${ev.energyAfter.toInt()}/${m.energyMax}", color = Dim, fontSize = 9.sp)
    }
}

@Composable
private fun OvChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFFE3F5F2) else Color(0xFFF3F4F6))
            .clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        Text(label, color = if (selected) Accent else OvSub(), fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun OvTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(7.dp))
            .background(if (selected) Accent else Color(0xFFF3F4F6))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (selected) Color.White else OvInk(), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun OvMini(label: String, enabled: Boolean, gold: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        color = when { !enabled -> Dim; gold -> Gold; else -> Accent },
        fontSize = 11.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .background(if (gold) Gold.copy(alpha = 0.08f) else Accent.copy(alpha = 0.06f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
    )
}

/** 返回行 */
@Composable
private fun OvBackRow(title: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onBack).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(6.dp))
            Text(title, color = OvInk(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Hairline()
    }
}

// ---------- 选人页 ----------

@Composable
private fun OvSlotPicker(repo: WikiRepository, roster: RosterStore, editor: OvTeamState, onDone: () -> Unit) {
    // 记录要编辑的槽位：这里先简化为依次选；实际上编辑器用 showSlotPick 记录槽位
    // 为与悬浮窗一致，我们用 editor 的 team 槽位状态：从 editor.slotIdx 读取
    val idx = editor.slotIdx
    val chars = remember(roster) { roster.characters.values.sortedBy { HsrData.character(it.id)?.releaseOrder ?: 0 } }
    Column(Modifier.fillMaxWidth()) {
        OvBackRow("${idx + 1} 号位") { onDone() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth().clickable { editor.setSlot(idx, null); onDone() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("空位（清空）", color = Dim, fontSize = 12.sp)
            }
            for (c in chars) {
                val ch = HsrData.character(c.id) ?: continue
                val used = editor.team?.slots?.indexOfFirst { it == c.id } ?: -1
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                        .background(if (used >= 0 && used != idx) Color(0xFFF3F4F6) else Color.Transparent)
                        .clickable(enabled = used < 0 || used == idx) { editor.setSlot(idx, c.id); onDone() }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WikiIcon(repo.characterIcon(ch.name), width = 26.dp, height = 26.dp, placeholderText = ch.name, shape = RoundedCornerShape(7.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(ch.name, color = if (used >= 0 && used != idx) Dim else OvInk(), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(if (used >= 0 && used != idx) "已在 ${used + 1} 号位" else "Lv.${c.level}", color = OvSub(), fontSize = 10.sp)
                }
            }
        }
    }
}

// ---------- 选队页 ----------

@Composable
private fun OvTeamPicker(teams: TeamStore, editor: OvTeamState, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        OvBackRow("选择队伍") { onDone() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            if (teams.teams.isEmpty()) {
                Text("还没有编队，点「新建」。", color = OvSub(), fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
            for (t in teams.teams) {
                val names = t.slots.map { s -> s?.let { HsrData.character(it)?.name ?: it } ?: "空位" }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                        .background(if (t.id == editor.teamId) Accent.copy(alpha = 0.08f) else Color.Transparent)
                        .clickable { editor.pickTeam(t.id); onDone() }.padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name, color = OvInk(), fontSize = 12.sp)
                        Text(names.joinToString(" / "), color = OvSub(), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (t.id == teams.activeTeamId) Text("当前", color = Accent, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun OvNewTeamPage(editor: OvTeamState, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth()) {
        OvBackRow("新建编队") { onDone() }
        Column(Modifier.padding(horizontal = 12.dp)) {
            OutlinedTextField(
                value = name, onValueChange = { if (it.length <= 12) name = it }, singleLine = true,
                placeholder = { Text("编队名称（可留空）", fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth(),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OvMini("创建", true) { editor.createTeam(name); onDone() }
                OvMini("取消", true) { onDone() }
            }
        }
    }
}

// ---------- 手动选人页（一次选 4 名） ----------

@Composable
private fun OvManualPick(roster: RosterStore, editor: OvTeamState, onDone: () -> Unit) {
    val chars = remember(roster) { roster.characters.values.sortedBy { HsrData.character(it.id)?.releaseOrder ?: 0 } }
    Column(Modifier.fillMaxWidth()) {
        OvBackRow("手动选人") { onDone() }
        Column(Modifier.padding(horizontal = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(Color(0xFFF3F4F6)).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    editor.manualSlots.mapIndexed { i, id -> id?.let { HsrData.character(it)?.name ?: it } ?: "空${i + 1}" }.joinToString(" / "),
                    color = OvSub(), fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Text("清空", color = Color(0xFFDC2626), fontSize = 10.sp, modifier = Modifier.clickable { for (i in 0..3) editor.manualSlots[i] = null }.padding(horizontal = 4.dp))
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            for (c in chars) {
                val ch = HsrData.character(c.id) ?: continue
                val chosen = editor.manualSlots.count { it == c.id }
                Row(
                    Modifier.fillMaxWidth().clickable {
                        val empty = editor.manualSlots.indexOfFirst { it == null }
                        if (empty >= 0 && chosen == 0) editor.manualSlots[empty] = c.id
                        else if (chosen > 0) { val k = editor.manualSlots.indexOf(c.id); if (k >= 0) editor.manualSlots[k] = null }
                    }.padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WikiIcon("", width = 22.dp, height = 22.dp, placeholderText = ch.name, shape = RoundedCornerShape(6.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(ch.name, color = if (chosen > 0) Accent else OvInk(), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    if (chosen > 0) Text("已选", color = Accent, fontSize = 10.sp)
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OvMini("使用这支队伍", true) { editor.confirmManualPick(); onDone() }
            OvMini("取消", true) { onDone() }
        }
    }
}

// ---------- 敌人选择页 ----------

@Composable
private fun OvEnemyPicker(state: OvEnemyState, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        OvBackRow("敌人设置") { onDone() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("none" to "不模拟", "stage" to "选关卡", "pick" to "挑怪", "custom" to "自定义", "dummy" to "木桩").forEach { (m, label) ->
                    OvChip(label, state.mode == m) { state.mode = m; state.touch() }
                }
            }
            Spacer(Modifier.height(6.dp))
            when (state.mode) {
                "stage" -> {
                    Text("关卡模式", color = OvSub(), fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        EnemyDb.allStages.map { it.first }.distinct().forEach { mk ->
                            OvChip(EnemyDb.stageModeName(mk), state.stageMode == mk) { state.selectStageMode(mk) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    val stages = EnemyDb.allStages.filter { it.first == state.stageMode }.map { it.second }
                    Column {
                        stages.forEach { st ->
                            Text(
                                st.name, color = if (st.id == state.stageId) Accent else OvInk(), fontSize = 11.sp,
                                modifier = Modifier.fillMaxWidth().clickable { state.selectStage(state.stageMode, st) }.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
                "pick" -> {
                    // 简化：列出部分怪物供选择
                    Text("点选添加敌人（可多选）", color = OvSub(), fontSize = 10.sp)
                    val all = remember { EnemyDb.monsters.entries.take(200).map { it.key to it.value.name } }
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        all.forEach { (id, name) ->
                            val picked = state.picks.any { it.first == id }
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    if (picked) state.picks.removeAll { it.first == id }
                                    else state.picks.add(id to state.pickLevel)
                                    state.touch()
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(name, color = if (picked) Accent else OvInk(), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                if (picked) Text("已选", color = Accent, fontSize = 9.sp)
                            }
                        }
                    }
                }
                "custom" -> {
                    Text("自定义敌人：名称 / 等级 / 速度", color = OvSub(), fontSize = 10.sp)
                    for (e in state.customs) {
                        Text("${e.name} Lv.${e.level} 速度${e.spd.toInt()}", color = OvInk(), fontSize = 11.sp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    Text("（在 App 里编辑自定义敌人）", color = Dim, fontSize = 10.sp)
                }
                "dummy" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("数量", color = OvSub(), fontSize = 11.sp)
                        OvMini("－", state.dummyCount > 1) { state.dummyCount--; state.touch() }
                        Text("${state.dummyCount}", color = OvInk(), fontSize = 12.sp)
                        OvMini("＋", state.dummyCount < 5) { state.dummyCount++; state.touch() }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("等级 ${state.dummyLevel} · 速度 ${state.dummySpd.toInt()}", color = OvSub(), fontSize = 11.sp)
                }
                else -> {
                    Text("不模拟敌人，仅模拟我方行动。", color = OvSub(), fontSize = 11.sp, modifier = Modifier.padding(vertical = 6.dp))
                }
            }
        }
    }
}

// ---------- 改招页 ----------

private data class OvOverrideResult(val ovs: Map<String, ActKind>, val tgts: Map<String, Int>)

@Composable
private fun OvOverridePicker(
    members: List<AxisMember>, enemies: List<AxisEnemy>,
    overrides: Map<String, ActKind>, targets: Map<String, Int>,
    onBack: () -> Unit, onDone: (OvOverrideResult) -> Unit
) {
    var localOv by remember { mutableStateOf(overrides) }
    var localTgt by remember { mutableStateOf(targets) }
    var selMember by remember { mutableStateOf(0) }
    var selTurn by remember { mutableStateOf(0) }
    val m = members.getOrNull(selMember)

    Column(Modifier.fillMaxWidth()) {
        OvBackRow("逐动改招") { onBack() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text("选择角色", color = OvSub(), fontSize = 10.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                members.forEachIndexed { i, mm -> OvChip(mm.name, i == selMember) { selMember = i; selTurn = 0 } }
            }
            Spacer(Modifier.height(4.dp))
            if (m != null) {
                Text("${m.name} 第 N 次行动", color = OvSub(), fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    for (tn in 0..5) OvChip("第${tn + 1}次", tn == selTurn) { selTurn = tn }
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OvMini("普攻", true, gold = localOv["$selMember-$selTurn"] == ActKind.BASIC) { localOv = localOv + ("$selMember-$selTurn" to ActKind.BASIC) }
                    OvMini("战技", true, gold = localOv["$selMember-$selTurn"] == ActKind.SKILL) { localOv = localOv + ("$selMember-$selTurn" to ActKind.SKILL) }
                    OvMini("恢复默认", true) { localOv = localOv - "$selMember-$selTurn"; localTgt = localTgt - "$selMember-$selTurn" }
                }
                if (enemies.size > 1) {
                    Spacer(Modifier.height(4.dp))
                    Text("技能目标", color = OvSub(), fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        enemies.withIndex().forEach { (ei, e) ->
                            OvChip(e.name.take(6), (localTgt["$selMember-$selTurn"] ?: 0) == ei) { localTgt = localTgt + ("$selMember-$selTurn" to ei) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OvMini("应用", true) { onDone(OvOverrideResult(localOv, localTgt)) }
            }
        }
    }
}

// ---------- 伤害报表页 ----------

@Composable
private fun OvDamageReport(
    events: List<AxisEvent>, members: List<AxisMember>, panels: List<PanelResult?>,
    enemies: List<AxisEnemy>, targetOverrides: Map<String, Int>, enemyLabel: String, onDone: () -> Unit
) {
    val totals = HashMap<String, Double>()
    var total = 0.0
    for (ev in events) {
        if (ev.enemyName != null) continue
        val p = panels.getOrNull(ev.memberIdx) ?: continue
        val m = members.getOrNull(ev.memberIdx) ?: continue
        val target = enemies.getOrNull(targetOverrides["${ev.memberIdx}-${ev.turnNo}"] ?: 0) ?: enemies.firstOrNull() ?: continue
        val d = DamageCalc.expected(p, m.element, m.charId, m.level, ev.kind, m.skillLevels[DamageCalc.actionKey(ev.kind)] ?: 1, target)
        if (d > 0) { totals[m.name] = (totals[m.name] ?: 0.0) + d; total += d }
    }
    Column(Modifier.fillMaxWidth()) {
        OvBackRow("伤害报表") { onDone() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text("敌人：$enemyLabel", color = OvSub(), fontSize = 10.sp)
            Text("总伤害 ≈ ${String.format(Locale.US, "%,d", Math.round(total))}", color = OvInk(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp))
            totals.entries.sortedByDescending { it.value }.forEach { (name, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = OvInk(), fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text(String.format(Locale.US, "%,d", Math.round(v)), color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(6.dp))
                    Text(if (total > 0) String.format(Locale.US, "%.0f%%", v / total * 100) else "-", color = OvSub(), fontSize = 10.sp)
                }
            }
        }
    }
}

// ---------- 保存/读取轴页 ----------

@Composable
private fun OvSavePage(
    saveStore: AxisSaveStore, editor: OvTeamState, teams: TeamStore, modes: List<HsrMode>,
    modeIdx: Int, tSel: Int, overrides: Map<String, ActKind>, targetOverrides: Map<String, Int>,
    members: List<AxisMember>, events: List<AxisEvent>, mode: HsrMode,
    onBack: () -> Unit,
    onApply: (String, Int, Int, Map<String, ActKind>, Map<String, Int>, String?, List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var ver by remember { mutableStateOf(0) }
    val saved = remember(ver) { saveStore.items.toList() }
    val clip = LocalClipboardManager.current
    var shareCode by remember { mutableStateOf<String?>(null) }
    var importText by remember { mutableStateOf("") }
    var importMsg by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth()) {
        OvBackRow("保存 / 读取行动轴") { onBack() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { if (it.length <= 12) name = it }, singleLine = true,
                    placeholder = { Text("轴名称（可留空）", fontSize = 11.sp) },
                    modifier = Modifier.weight(1f),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp)
                )
                OvMini("保存当前轴", true) {
                    val ovs = overrides.mapValues { it.value.name }
                    saveStore.add(
                        name,
                        if (editor.teamId == ManualTeamId) null else editor.teamId,
                        modeIdx, tSel, ovs,
                        editor.manualTeam?.slots?.mapNotNull { it } ?: emptyList(),
                        targetOverrides.mapValues { it.value.toString() }
                    )
                    name = ""
                    ver++
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OvMini("分享码", true) {
                    shareCode = AxisSaveStore.encode(
                        SavedAxis("", name.ifBlank { "分享轴" },
                            if (editor.teamId == ManualTeamId) null else editor.teamId,
                            modeIdx, tSel, overrides.mapValues { it.value.name },
                            editor.manualTeam?.slots?.mapNotNull { it } ?: emptyList(),
                            targetOverrides.mapValues { it.value.toString() })
                    )
                }
                OvMini("复制分享码", shareCode != null) {
                    shareCode?.let { clip.setText(AnnotatedString(it)) }
                }
            }
            shareCode?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = OvInk(), fontSize = 9.sp, fontFamily = FontFamily.Monospace, lineHeight = 13.sp)
            }
            Spacer(Modifier.height(6.dp))
            // 导入分享码
            OutlinedTextField(
                value = importText, onValueChange = { importText = it; importMsg = null }, singleLine = false,
                placeholder = { Text("粘贴 FFX1: 分享码", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth().heightIn(max = 90.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                OvMini("导入分享码", importText.isNotBlank()) {
                    val a = AxisSaveStore.decode(importText)
                    if (a == null) importMsg = "分享码无法识别"
                    else { saveStore.items.add(a); saveStore.save(); ver++; importMsg = "已导入"; importText = "" }
                }
                importMsg?.let { Text(it, color = Accent, fontSize = 10.sp) }
            }
            Spacer(Modifier.height(4.dp))
            if (saved.isEmpty()) Text("还没有保存过轴。", color = Dim, fontSize = 11.sp)
            for (a in saved) {
                val tm = if (a.memberIds.isNotEmpty()) "手动队伍" else teams.teams.firstOrNull { it.id == a.teamId }?.name ?: "未知队伍"
                val md = modes.getOrNull(a.modeIdx)?.shortName ?: "模式"
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                        .clickable {
                            onApply(
                                a.name, a.modeIdx, a.t,
                                a.overrides.mapNotNull { (k, v) -> ActKind.entries.firstOrNull { it.name == v }?.let { k to it } }.toMap(),
                                a.targets.mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it } }.toMap(),
                                a.teamId, a.memberIds
                            )
                        }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, color = OvInk(), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("$tm · $md · ${a.t}T" + if (a.overrides.isNotEmpty()) " · 改招${a.overrides.size}处" else "", color = OvSub(), fontSize = 10.sp)
                    }
                    Text("删除", color = Color(0xFFDC2626), fontSize = 11.sp, modifier = Modifier.clip(RoundedCornerShape(5.dp)).clickable { saveStore.remove(a.id); ver++ }.padding(horizontal = 4.dp, vertical = 2.dp))
                }
            }
        }
    }
}

// ---------- 配速求解页 ----------

@Composable
private fun OvSpeedPage(members: List<AxisMember>, mode: HsrMode, onBack: () -> Unit) {
    var modeIdx by remember { mutableStateOf(0) }
    var charIdx by remember { mutableStateOf(0) }
    var needActions by remember { mutableStateOf(4) }
    val md = HsrData.modes.getOrElse(modeIdx) { mode }
    val curSpd = members.getOrNull(charIdx)?.spd
    Column(Modifier.fillMaxWidth()) {
        OvBackRow("配速求解") { onBack() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            if (members.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    members.withIndex().forEach { (i, m) -> OvChip("${m.name} ${AxisEngine.fmtAv(m.spd)}速", i == charIdx) { charIdx = i } }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                HsrData.modes.forEachIndexed { i, m -> OvChip(m.shortName, i == modeIdx) { modeIdx = i } }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("目标行动次数", color = OvSub(), fontSize = 11.sp)
                OvMini("－", needActions > 1) { needActions-- }
                Text("$needActions 动", color = OvInk(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OvMini("＋", needActions < 12) { needActions++ }
            }
            Spacer(Modifier.height(4.dp))
            for (t in 0..md.maxT) {
                val totalAv = md.totalAv(t)
                val req = Math.ceil(10000.0 * needActions / totalAv * 10.0 - 1e-9) / 10.0
                val canNow = curSpd?.let { (it * totalAv / 10000.0 + 1e-9).toInt() }
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${t}T · ${AxisEngine.fmtAv(totalAv)} AV", color = OvInk(), fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("需要 ${String.format(Locale.US, "%.1f", req)} 速", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (curSpd != null) {
                        val diff = req - curSpd
                        val diffText = when {
                            diff > 0.05 -> "还差 ${String.format(Locale.US, "%.1f", diff)} 速"
                            diff < -0.05 -> "已超 ${String.format(Locale.US, "%.1f", -diff)} 速"
                            else -> "刚好达标"
                        }
                        Text(String.format(Locale.US, "当前 %.1f 速可行动 %d 次 · %s", curSpd, canNow ?: 0, diffText), color = if (diff > 0.05) Color(0xFFDC2626) else OvSub(), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

// ---------- 手动排轴 ----------

@Composable
private fun OvManualAxis(
    repo: WikiRepository, members: List<AxisMember>, mode: HsrMode,
    overrides: Map<String, ActKind>, targetOverrides: Map<String, Int>,
    enemies: List<AxisEnemy>, maxHeight: Dp
) {
    // 手动排轴：从 overrides 还原初始选择序列
    var log by remember(members) { mutableStateOf(preLogToChoices(members, mode, overrides)) }
    val enemyEvents = remember(enemies, mode) { EnemyDb.enemyEvents(enemies, mode, mode.totalAv(mode.maxT)) }
    val enemyLabel = ""

    val st = remember(log, members, enemyEvents) {
        if (members.isEmpty()) null else {
            val sim = AxisSim(members, mode)
            val evs = ArrayList<AxisEvent>()
            for ((idx, kind) in log) {
                if (kind == ActKind.ULT) evs += sim.takeUlt(idx) else evs += sim.takeTurn(idx, kind)
            }
            val p = sim.nextIdx()
            val maxAv = mode.totalAv(mode.maxT)
            val finished = sim.nextAv[p] > maxAv + 1e-9
            val limit = if (finished) maxAv + 1e-9 else sim.nextAv[p] - 1e-9
            val merged = (evs + enemyEvents.filter { it.av <= limit }).sortedWith(compareBy<AxisEvent> { it.av }.thenBy { if (it.enemyIdx >= 0) 1 else 0 })
            Triple(sim, merged, p to finished)
        }
    }
    if (st == null) {
        Text("还没有可用的队伍。", color = OvSub(), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        return
    }
    val (sim, evs, pf) = st
    val (pending, finished) = pf
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("手动排轴 · 逐动选择", color = OvSub(), fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text("战技点 ${sim.sp}", color = OvInk(), fontSize = 10.sp)
            Spacer(Modifier.width(6.dp))
            if (log.isNotEmpty()) {
                OvMini("撤销", true) { log = log.dropLast(1) }
                Spacer(Modifier.width(4.dp))
                OvMini("重置", true) { log = emptyList() }
            }
        }
        Spacer(Modifier.height(4.dp))
        if (finished) {
            Text("本轮已打完（总 ${AxisEngine.fmtAv(mode.totalAv(mode.maxT))} AV）", color = OvInk(), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        } else {
            val pm = members[pending]
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFF3F4F6)).padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val pmChar = HsrData.character(pm.charId)
                    WikiIcon(pmChar?.let { repo.characterIcon(it.name) } ?: "", width = 26.dp, height = 26.dp, placeholderText = pm.name, shape = RoundedCornerShape(7.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("轮到 ${pm.name}", color = OvInk(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("AV ${AxisEngine.fmtAv(sim.nextAv[pending])}", color = OvSub(), fontSize = 10.sp)
                }
                Spacer(Modifier.height(2.dp))
                Text("能量 ${sim.energy[pending].toInt()}/${pm.energyMax} · 速度 ${AxisEngine.fmtAv(pm.spd)}", color = OvSub(), fontSize = 10.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OvMini("普攻", true) { log = log + (pending to ActKind.BASIC) }
                    OvMini("战技", sim.sp > 0) { log = log + (pending to ActKind.SKILL) }
                    OvMini("终结技", sim.canUlt(pending), gold = true) { log = log + (pending to ActKind.ULT) }
                }
                val others = members.indices.filter { it != pending && sim.canUlt(it) }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("可插入终结技：", color = OvSub(), fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        for (i in others) OvMini("${members[i].name}·终结技", true, gold = true) { log = log + (i to ActKind.ULT) }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
            evs.forEach { ev -> OvAxisRow(repo, members, ev) }
        }
    }
}

private fun preLogToChoices(members: List<AxisMember>, mode: HsrMode, overrides: Map<String, ActKind>): List<Pair<Int, ActKind>> {
    if (overrides.isEmpty() || members.isEmpty()) return emptyList()
    val sim = AxisSim(members, mode)
    val out = ArrayList<Pair<Int, ActKind>>()
    val maxAv = mode.totalAv(mode.maxT)
    var guard = 0
    while (guard++ < 300) {
        val idx = sim.nextIdx()
        if (sim.nextAv[idx] > maxAv + 1e-9) break
        val want = overrides["$idx-${sim.turnCounts[idx]}"] ?: break
        val act = if (want == ActKind.SKILL && sim.sp > 0) ActKind.SKILL else ActKind.BASIC
        sim.takeTurn(idx, act)
        out += idx to act
    }
    return out
}
