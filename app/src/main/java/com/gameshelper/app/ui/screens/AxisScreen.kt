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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.gameshelper.app.ui.components.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.ActKind
import com.gameshelper.app.hsr.AxisEngine
import com.gameshelper.app.hsr.AxisEvent
import com.gameshelper.app.hsr.AxisEnemy
import com.gameshelper.app.hsr.AxisMember
import com.gameshelper.app.hsr.DamageCalc
import com.gameshelper.app.hsr.EnemyDb
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStage
import com.gameshelper.app.hsr.PanelResult
import com.gameshelper.app.hsr.WaveBattle
import com.gameshelper.app.overlay.AxisStepOverlayService
import com.gameshelper.app.overlay.buildAxisSteps
import com.gameshelper.app.hsr.AxisSaveStore
import com.gameshelper.app.hsr.AxisSim
import com.gameshelper.app.hsr.SavedAxis
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrMode
import com.gameshelper.app.hsr.HsrTeam
import com.gameshelper.app.hsr.RosterCharacter
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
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
import com.gameshelper.app.wiki.WikiRepository
import java.util.Locale

private val MEMBER_COLORS = listOf(Accent, Gold, Color(0xFF7C3AED), Green)
private const val MANUAL_TEAM_ID = "__manual__"

private fun fallbackModes(): List<HsrMode> = listOf(
    HsrMode("moc", "混沌回忆", "混沌", 150.0, 100.0, 3),
    HsrMode("xugou", "虚构叙事", "虚构", 150.0, 100.0, 3),
    HsrMode("mori", "末日幻影", "末日", 150.0, 100.0, 4)
)

private fun modeList(): List<HsrMode> = HsrData.modes.ifEmpty { fallbackModes() }

/** 行动轴 / 手动排轴共用的内嵌编队编辑状态 */
private class TeamEditorState(
    val rosterStore: RosterStore,
    val teamStore: TeamStore,
    initialTeamId: String?,
    initialMemberIds: List<String>,
    openManualPick: Boolean = false
) {
    val manualSlots = mutableStateListOf<String?>()
    var teamId by mutableStateOf(
        if (initialMemberIds.isNotEmpty()) MANUAL_TEAM_ID
        else initialTeamId ?: teamStore.activeTeamId ?: teamStore.teams.firstOrNull()?.id
    )
    var teamVer by mutableStateOf(0)
    var showTeamPick by mutableStateOf(false)
    var showSlotPick by mutableStateOf<Int?>(null)
    var showBuildPick by mutableStateOf<Int?>(null)
    var showNewTeam by mutableStateOf(false)
    var newTeamName by mutableStateOf("")
    var showManualPick by mutableStateOf(openManualPick)
    var onChanged: () -> Unit = {}

    init {
        manualSlots.addAll(initialMemberIds.take(4))
        while (manualSlots.size < 4) manualSlots.add(null)
    }

    val manualTeam: HsrTeam?
        get() = if (manualSlots.any { it != null }) HsrTeam(
            id = MANUAL_TEAM_ID,
            name = "手动队伍",
            slots = manualSlots.toList(),
            builds = listOf(null, null, null, null)
        ) else null

    val team: HsrTeam?
        get() {
            // 读取 teamVer，确保 Compose 重组能订阅编队变更
            val v = teamVer
            if (v < 0) return null
            return if (teamId == MANUAL_TEAM_ID) manualTeam else teamStore.teams.firstOrNull { it.id == teamId }
        }

    fun setSlotMember(idx: Int, id: String?) {
        if (teamId == MANUAL_TEAM_ID) {
            manualSlots[idx] = id
            onChanged()
            return
        }
        val cur = team
        if (cur == null) {
            val slots = MutableList<String?>(4) { null }
            slots[idx] = id
            val created = teamStore.addTeam("编队 ${teamStore.teams.size + 1}", slots)
            teamId = created.id
            teamVer++
            onChanged()
            return
        }
        val slots = cur.slots.toMutableList().also { it[idx] = id }
        val builds = cur.builds.toMutableList()
        while (builds.size < 4) builds.add(null)
        if (id == null) builds[idx] = null
        teamStore.updateTeam(cur.copy(slots = slots, builds = builds))
        teamVer++
        onChanged()
    }

    fun setSlotBuild(idx: Int, buildId: String?) {
        val cur = team ?: return
        if (cur.id == MANUAL_TEAM_ID) return
        val builds = cur.builds.toMutableList()
        while (builds.size < 4) builds.add(null)
        builds[idx] = buildId
        teamStore.updateTeam(cur.copy(builds = builds))
        teamVer++
        onChanged()
    }

    fun pickTeam(id: String) {
        teamId = id
        teamStore.setActive(id)
        onChanged()
    }

    fun createTeam(name: String) {
        val created = teamStore.addTeam(name.trim(), listOf(null, null, null, null))
        teamId = created.id
        teamVer++
        onChanged()
    }

    fun confirmManualPick() {
        if (manualSlots.any { it != null }) {
            teamId = MANUAL_TEAM_ID
            onChanged()
        }
    }
}

/** 敌人配置解析结果（行动轴 / 手动排轴共用） */
private data class ResolvedEnemySetup(
    val label: String,
    val detail: String,
    val enemies: List<AxisEnemy>,
    /** 按波次分组的敌人；选关卡时为整半场波次，其余模式只有一波 */
    val waves: List<List<AxisEnemy>> = if (enemies.isEmpty()) emptyList() else listOf(enemies)
)

/** 敌人配置（对齐原版 enemy：不模拟敌人 / 选关卡 / 自己挑怪 / 自定义敌人 / 木桩） */
private class EnemySetupState {
    var mode by mutableStateOf("none")
    var showPicker by mutableStateOf(false)
    /** 非「选关卡」时手动选的战斗模式（选关卡时按原版规则由关卡派生） */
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
        if (def != null) {
            stageId = def.first.id
            floorIdx = def.second
        } else {
            stageId = null
            floorIdx = 0
        }
        halfIdx = 0
        touch()
    }

    fun selectStage(mk: String, stage: HsrStage) {
        stageMode = mk
        stageId = stage.id
        floorIdx = 0
        halfIdx = 0
        touch()
    }

    fun selectFloor(idx: Int) {
        floorIdx = idx
        halfIdx = 0
        touch()
    }

    fun selectHalf(idx: Int) {
        halfIdx = idx
        touch()
    }

    /** 原版 It：选关卡时由关卡模式+层名决定战斗模式 */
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

    fun resolve(): ResolvedEnemySetup {
        if (version < 0) return ResolvedEnemySetup("不模拟敌人", "", emptyList())
        return when (mode) {
            "stage" -> {
                val id = stageId
                val pair = id?.let { sid -> EnemyDb.allStages.firstOrNull { it.second.id == sid } }
                if (pair == null) {
                    ResolvedEnemySetup("选关卡 · 未选择", "点这里选择模式、关卡与上下半", emptyList())
                } else {
                    val (mk, stage) = pair
                    val floor = stage.floors.getOrNull(floorIdx) ?: stage.floors.firstOrNull()
                    if (floor == null) {
                        ResolvedEnemySetup("${EnemyDb.stageModeName(mk)} · ${stage.name}", "该关卡没有层数数据", emptyList())
                    } else {
                        val hi = halfIdx.coerceIn(0, (floor.halves.size - 1).coerceAtLeast(0))
                        val labels = EnemyDb.halfLabels(mk, floor)
                        val node = if (labels.size > 1) " · " + labels.getOrElse(hi) { "" } else ""
                        val label = "${EnemyDb.stageModeName(mk)} · ${floor.name}$node"
                        val waves = EnemyDb.stageWaves(floor, hi)
                        val lines = waves.mapIndexed { i, w ->
                            "第 ${i + 1} 波：" + w.joinToString("、") { "${it.name}(${it.level}级)" }
                        }
                        ResolvedEnemySetup(
                            label = label,
                            detail = lines.joinToString("\n").ifBlank { "该半场没有敌人数据" },
                            enemies = waves.firstOrNull() ?: emptyList(),
                            waves = waves
                        )
                    }
                }
            }
            "pick" -> {
                val enemies = picks.mapNotNull { (id, lv) -> EnemyDb.pickEnemy(id, lv) }
                if (enemies.isEmpty()) ResolvedEnemySetup("自己挑怪 · 未选择", "点这里搜索并添加敌人", emptyList())
                else ResolvedEnemySetup(
                    "自选敌人 ×${enemies.size}",
                    enemies.joinToString("、") { "${it.name}(${it.level}级)" },
                    enemies
                )
            }
            "custom" -> {
                val enemies = customs.toList()
                if (enemies.isEmpty()) ResolvedEnemySetup("自定义敌人 · 未添加", "点这里添加自定义敌人", emptyList())
                else ResolvedEnemySetup(
                    "自定义敌人 ×${enemies.size}",
                    enemies.joinToString("、") { "${it.name}(${it.level}级)" },
                    enemies
                )
            }
            "dummy" -> {
                val cnt = dummyCount.coerceIn(1, 5)
                val enemies = List(cnt) { EnemyDb.dummyEnemy(dummyLevel, dummySpd) }
                ResolvedEnemySetup("木桩 ×$cnt", "等级 $dummyLevel · 速度 ${AxisEngine.fmtAv(dummySpd)}", enemies)
            }
            else -> ResolvedEnemySetup("不模拟敌人", "仅模拟我方行动", emptyList())
        }
    }
}

/** 行动轴 / 手动排轴顶部共用的内嵌编队编辑区 */
@Composable
private fun TeamEditorCard(
    repo: WikiRepository,
    rosterStore: RosterStore,
    state: TeamEditorState
) {
    val team = state.team
    Column(
        Modifier.fillMaxWidth().pagePadding()
            .clip(RoundedCornerShape(10.dp)).background(AppSurfaceHi)
            .border(1.dp, AppBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("编队", color = TextSecondary, fontSize = 11.sp)
            Spacer(Modifier.width(6.dp))
            Text(
                team?.name ?: "未建立",
                color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                "切换", color = Accent, fontSize = 11.sp,
                modifier = Modifier.clickable { state.showTeamPick = true }.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Text(
                "新建", color = Accent, fontSize = 11.sp,
                modifier = Modifier.clickable { state.showNewTeam = true }.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Text(
                "手动", color = Accent, fontSize = 11.sp,
                modifier = Modifier.clickable { state.showManualPick = true }.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0..3) {
                val cid = team?.slots?.getOrNull(i)
                val ch = cid?.let { HsrData.character(it) }
                val buildName = cid?.let { c ->
                    team?.builds?.getOrNull(i)?.let { bid ->
                        rosterStore.get(c)?.builds?.firstOrNull { it.id == bid }?.name
                    }
                }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(AppSurface)
                        .clickable { state.showSlotPick = i }
                        .padding(vertical = 7.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WikiIcon(
                        path = ch?.let { repo.characterIcon(it.name) } ?: "",
                        width = 30.dp, height = 30.dp,
                        placeholderText = ch?.name ?: "空",
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        ch?.name ?: "${i + 1}号位",
                        color = if (ch != null) TextPrimary else Dim,
                        fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildName ?: "实际配装",
                        color = if (buildName != null) Accent else Dim,
                        fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { state.showBuildPick = i }.padding(vertical = 1.dp)
                    )
                }
            }
        }
    }
}

/** 内嵌编队编辑区的弹窗集合 */
@Composable
private fun TeamEditorDialogs(
    repo: WikiRepository,
    rosterStore: RosterStore,
    teamStore: TeamStore,
    state: TeamEditorState
) {
    if (state.showTeamPick) {
        AlertDialog(
            onDismissRequest = { state.showTeamPick = false },
            title = { Text("选择队伍") },
            text = {
                if (teamStore.teams.isEmpty()) {
                    Text("还没有编队，点上方「新建」即可在这里创建。", color = TextSecondary, fontSize = 13.sp)
                } else {
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        for (t in teamStore.teams) {
                            val names = t.slots.map { s -> s?.let { HsrData.character(it)?.name ?: it } ?: "空位" }
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (t.id == state.teamId) Accent.copy(alpha = 0.08f) else Color.Transparent)
                                    .clickable { state.pickTeam(t.id); state.showTeamPick = false }
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.name, color = TextPrimary, fontSize = 14.sp)
                                    Text(names.joinToString(" / "), color = TextSecondary, fontSize = 11.sp)
                                }
                                if (t.id == teamStore.activeTeamId) Text("当前", color = Accent, fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { state.showTeamPick = false }) { Text("关闭", color = Accent) } }
        )
    }

    state.showSlotPick?.let { idx ->
        val chars = rosterStore.characters.values.sortedBy { HsrData.character(it.id)?.releaseOrder ?: 0 }
        AlertDialog(
            onDismissRequest = { state.showSlotPick = null },
            title = { Text("${idx + 1} 号位") },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth().clickable { state.setSlotMember(idx, null); state.showSlotPick = null }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { Text("空位（清空）", color = Dim, fontSize = 13.sp) }
                    for (c in chars) {
                        val ch = HsrData.character(c.id) ?: continue
                        val used = state.team?.slots?.indexOfFirst { it == c.id } ?: -1
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (used >= 0 && used != idx) AppSurfaceHi else Color.Transparent)
                                .clickable(enabled = used < 0 || used == idx) {
                                    state.setSlotMember(idx, c.id)
                                    state.showSlotPick = null
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = repo.characterIcon(ch.name),
                                width = 30.dp, height = 30.dp,
                                placeholderText = ch.name,
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                ch.name, color = if (used >= 0 && used != idx) Dim else TextPrimary,
                                fontSize = 13.sp, modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (used >= 0 && used != idx) "已在 ${used + 1} 号位" else "Lv.${c.level}",
                                color = TextSecondary, fontSize = 11.sp
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { state.showSlotPick = null }) { Text("取消", color = TextSecondary) } }
        )
    }

    state.showBuildPick?.let { idx ->
        val cid = state.team?.slots?.getOrNull(idx)
        val builds = cid?.let { rosterStore.get(it)?.builds } ?: emptyList()
        AlertDialog(
            onDismissRequest = { state.showBuildPick = null },
            title = { Text("${idx + 1} 号位配装") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth().clickable { state.setSlotBuild(idx, null); state.showBuildPick = null }
                            .padding(vertical = 9.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("实际装配（角色页当前配置）", color = TextPrimary, fontSize = 13.sp)
                    }
                    for (b in builds) {
                        Row(
                            Modifier.fillMaxWidth().clickable { state.setSlotBuild(idx, b.id); state.showBuildPick = null }
                                .padding(vertical = 9.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(b.name, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("Lv.${b.level} · E${b.eidolon}", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                    if (cid == null) Text("先给这个位置选角色，再切换配装。", color = Dim, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { state.showBuildPick = null }) { Text("取消", color = TextSecondary) } }
        )
    }

    if (state.showNewTeam) {
        AlertDialog(
            onDismissRequest = { state.showNewTeam = false },
            title = { Text("新建编队") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = state.newTeamName,
                    onValueChange = { if (it.length <= 12) state.newTeamName = it },
                    singleLine = true,
                    placeholder = { Text("编队名称（可留空）", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.createTeam(state.newTeamName)
                    state.newTeamName = ""
                    state.showNewTeam = false
                }) { Text("创建", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { state.showNewTeam = false }) { Text("取消", color = TextSecondary) } }
        )
    }

    if (state.showManualPick) {
        val chars = rosterStore.characters.values.sortedBy { HsrData.character(it.id)?.releaseOrder ?: 0 }
        AlertDialog(
            onDismissRequest = { state.showManualPick = false },
            title = { Text("手动选人放入行动轴") },
            text = {
                Column(Modifier.heightIn(max = 460.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(AppSurfaceHi)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            state.manualSlots.mapIndexed { i, id ->
                                id?.let { HsrData.character(it)?.name ?: it } ?: "空${i + 1}"
                            }.joinToString(" / "),
                            color = TextSecondary, fontSize = 11.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "清空", color = Danger, fontSize = 12.sp,
                            modifier = Modifier.clickable {
                                for (i in 0..3) state.manualSlots[i] = null
                            }.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (chars.isEmpty()) {
                        Text("角色仓库还没有角色，请先到「角色」里添加。", color = Danger, fontSize = 12.sp)
                    } else {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            for (c in chars) {
                                val ch = HsrData.character(c.id) ?: continue
                                val selected = state.manualSlots.indexOf(c.id) >= 0
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) AccentSoft else Color.Transparent)
                                        .clickable {
                                            val idx = state.manualSlots.indexOf(c.id)
                                            if (idx >= 0) state.manualSlots[idx] = null
                                            else {
                                                val empty = state.manualSlots.indexOfFirst { it == null }
                                                if (empty >= 0) state.manualSlots[empty] = c.id
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    WikiIcon(
                                        path = repo.characterIcon(ch.name),
                                        width = 32.dp, height = 32.dp,
                                        placeholderText = ch.name,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(ch.name, color = if (selected) Accent else TextPrimary, fontSize = 13.sp)
                                        Text("Lv.${c.level}", color = TextSecondary, fontSize = 11.sp)
                                    }
                                    if (selected) Text("已选", color = Accent, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    state.confirmManualPick()
                    state.showManualPick = false
                }) { Text("完成", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { state.showManualPick = false }) { Text("取消", color = TextSecondary) } }
        )
    }
}

private data class DamageRow(
    val name: String,
    val hits: Int,
    val total: Double,
    val basic: Double,
    val skill: Double,
    val ult: Double
)

private data class DamageReport(
    val total: Double,
    val rows: List<DamageRow>,
    val targetName: String?
)

private fun computeDamageReport(
    events: List<AxisEvent>,
    members: List<AxisMember>,
    panels: List<PanelResult?>,
    enemies: List<AxisEnemy>,
    targetOverrides: Map<String, Int>
): DamageReport {
    if (enemies.isEmpty() || members.isEmpty()) return DamageReport(0.0, emptyList(), null)
    val total = DoubleArray(members.size)
    val basic = DoubleArray(members.size)
    val skill = DoubleArray(members.size)
    val ult = DoubleArray(members.size)
    val hits = IntArray(members.size)
    for (ev in events) {
        if (ev.enemyName != null) continue
        val mi = ev.memberIdx
        if (mi !in members.indices || mi >= panels.size) continue
        val p = panels[mi] ?: continue
        val m = members[mi]
        val target = enemies.getOrNull(targetOverrides["$mi-${ev.turnNo}"] ?: 0) ?: enemies.firstOrNull() ?: continue
        val lv = m.skillLevels[when (ev.kind) {
            ActKind.BASIC -> "basic"
            ActKind.SKILL -> "skill"
            ActKind.ULT -> "ult"
        }] ?: 1
        val d = DamageCalc.expected(p, m.element, m.charId, m.level, ev.kind, lv, target)
        if (d <= 0.0) continue
        total[mi] += d
        hits[mi]++
        when (ev.kind) {
            ActKind.BASIC -> basic[mi] += d
            ActKind.SKILL -> skill[mi] += d
            ActKind.ULT -> ult[mi] += d
        }
    }
    val rows = members.indices.mapNotNull { i ->
        if (total[i] <= 0.0) null
        else DamageRow(members[i].name, hits[i], total[i], basic[i], skill[i], ult[i])
    }
    return DamageReport(total.sum(), rows, enemies.firstOrNull()?.name)
}

@Composable
private fun DamageReportDialog(report: DamageReport, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("伤害报表") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (report.rows.isEmpty()) {
                    Text("当前没有可计算的伤害（需要先选敌人，且角色有对应技能数据）。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                } else {
                    Text(
                        "期望总伤害 ≈ ${String.format(Locale.US, "%,d", Math.round(report.total))}",
                        color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "按首目标抗性/韧性/防御估算，不含敌方伤害、溢出伤害与后续波次重算；仅供排轴参考。",
                        color = Dim, fontSize = 10.sp, lineHeight = 15.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    for (r in report.rows) {
                        val pct = if (report.total > 0) r.total / report.total * 100.0 else 0.0
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Text("${r.hits} 动 · ${String.format(Locale.US, "%.1f", pct)}%", color = TextSecondary, fontSize = 11.sp)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                String.format(Locale.US, "总 %,d · 普攻 %,d · 战技 %,d · 终结技 %,d", Math.round(r.total), Math.round(r.basic), Math.round(r.skill), Math.round(r.ult)),
                                color = TextSecondary, fontSize = 10.sp
                            )
                        }
                    }
                    report.targetName?.let {
                        Spacer(Modifier.height(6.dp))
                        Text("首目标：$it", color = Dim, fontSize = 10.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = Accent) } }
    )
}

// ==================== 敌人配置弹窗 ====================

@Composable
private fun EnemyPickerDialog(state: EnemySetupState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("敌人") },
        text = {
            Column(Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val modeTabs = listOf(
                        "none" to "不模拟敌人",
                        "stage" to "选关卡",
                        "pick" to "自己挑怪",
                        "custom" to "自定义敌人",
                        "dummy" to "木桩"
                    )
                    for ((k, label) in modeTabs) {
                        FilterTab(label, state.mode == k) {
                            state.mode = k
                            if (k == "stage" && state.stageId == null) state.selectStageMode(state.stageMode)
                            else state.touch()
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                // 原版：选关卡时模式由关卡决定；其余敌人才手选战斗模式
                if (state.mode == "stage") {
                    val derivedName = state.stageDrivenModeId()?.let { id -> modeList().firstOrNull { it.id == id }?.name }
                    Text(
                        "轮次模式：由所选关卡决定" + (derivedName?.let { "（$it）" } ?: ""),
                        color = TextSecondary, fontSize = 11.sp
                    )
                } else {
                    Text("轮次模式", color = TextSecondary, fontSize = 11.sp)
                    Spacer(Modifier.height(2.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        for (m in modeList()) {
                            FilterTab(m.name, state.manualModeId == m.id) {
                                state.manualModeId = m.id
                                state.touch()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                when (state.mode) {
                    "stage" -> StageEnemyTab(state)
                    "pick" -> PickEnemyTab(state)
                    "custom" -> CustomEnemyTab(state)
                    "dummy" -> DummyEnemyTab(state)
                    else -> Text(
                        "不模拟敌人：只排我方行动，不生成敌方行动。",
                        color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成", color = Accent) } }
    )
}

@Composable
private fun StageEnemyTab(state: EnemySetupState) {
    val stageModes = EnemyDb.stageModeNames.keys.filter { EnemyDb.liveStages(it).isNotEmpty() }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (mk in stageModes) {
            FilterTab(EnemyDb.stageModeName(mk), mk == state.stageMode) { state.selectStageMode(mk) }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("关卡组", color = TextSecondary, fontSize = 11.sp)
    Spacer(Modifier.height(3.dp))
    val stages = EnemyDb.liveStages(state.stageMode)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (st in stages) {
            val sel = st.id == state.stageId
            Text(
                st.name, color = if (sel) Color.White else TextPrimary, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(7.dp))
                    .background(if (sel) Accent else AppSurfaceHi)
                    .clickable { state.selectStage(state.stageMode, st) }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
    val stage = stages.firstOrNull { it.id == state.stageId }
    if (stage != null) {
        Spacer(Modifier.height(8.dp))
        Text("层数", color = TextSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(3.dp))
        for ((fi, fl) in stage.floors.withIndex()) {
            val sel = fi == state.floorIdx
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (sel) AccentSoft else Color.Transparent)
                    .clickable { state.selectFloor(fi) }
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text(
                    EnemyDb.floorLabel(stage, fl),
                    color = if (sel) Accent else TextPrimary, fontSize = 12.sp
                )
                val flHalf = fl.halves.firstOrNull()
                if (flHalf != null) {
                    Text(
                        "等级 ${flHalf.level} · ${fl.halves.size} 个半场 · 共 ${flHalf.waves.size} 波",
                        color = TextSecondary, fontSize = 10.sp
                    )
                }
            }
        }
        val fl = stage.floors.getOrNull(state.floorIdx)
        if (fl != null && fl.halves.size > 1) {
            Spacer(Modifier.height(6.dp))
            Text("节点", color = TextSecondary, fontSize = 11.sp)
            Spacer(Modifier.height(3.dp))
            val labels = EnemyDb.halfLabels(state.stageMode, fl)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in fl.halves.indices) {
                    val sel = i == state.halfIdx
                    Text(
                        labels.getOrElse(i) { "第 ${i + 1} 队" },
                        color = if (sel) Color.White else TextPrimary, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(7.dp))
                            .background(if (sel) Accent else AppSurfaceHi)
                            .clickable { state.selectHalf(i) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
        if (fl != null) {
            val preview = EnemyDb.stageWaves(fl, state.halfIdx).flatten().distinctBy { it.id }
            if (preview.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("本节点敌人", color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (e in preview.take(10)) {
                        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            WikiIcon(
                                path = HsrData.assetPath(e.icon),
                                width = 36.dp, height = 36.dp,
                                placeholderText = e.name.take(1),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(e.name, color = TextSecondary, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickEnemyTab(state: EnemySetupState) {
    var query by remember { mutableStateOf("") }
    var lvText by remember { mutableStateOf(state.pickLevel.toString()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("搜索敌人名称", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
        androidx.compose.material3.OutlinedTextField(
            value = lvText,
            onValueChange = { s ->
                if (s.length <= 3 && s.all { it.isDigit() }) {
                    lvText = s
                    s.toIntOrNull()?.let { state.pickLevel = it.coerceIn(1, 120) }
                }
            },
            singleLine = true,
            placeholder = { Text("等级", fontSize = 12.sp) },
            modifier = Modifier.width(76.dp)
        )
    }
    Spacer(Modifier.height(6.dp))
    Text("已选 ${state.picks.size} 个（点搜索结果添加 / 移除）", color = TextSecondary, fontSize = 11.sp)
    for ((id, lv) in state.picks.toList()) {
        val d = EnemyDb.monsters[id]
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (d != null) {
                WikiIcon(
                    path = HsrData.assetPath(d.icon),
                    width = 26.dp, height = 26.dp,
                    placeholderText = d.name.take(1),
                    shape = RoundedCornerShape(6.dp)
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                "${d?.name ?: id}  Lv.$lv", color = Accent, fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                "移除", color = Danger, fontSize = 11.sp,
                modifier = Modifier.clickable {
                    state.picks.removeAll { it.first == id && it.second == lv }
                    state.touch()
                }.padding(4.dp)
            )
        }
    }
    if (query.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        val results = EnemyDb.searchMonsters(query, 20)
        if (results.isEmpty()) Text("没有找到敌人", color = Dim, fontSize = 12.sp)
        for (d in results) {
            val picked = state.picks.any { it.first == d.id }
            val rawSpd = d.base[3] * d.mod[3] + d.add[3]
            val rawTough = (d.base[4] * d.mod[4] + d.add[4]) / 3.0
            val rank = when (d.rank) {
                "boss" -> "首领"
                "elite" -> "精英"
                else -> "普通"
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (picked) AccentSoft else Color.Transparent)
                    .clickable {
                        if (picked) state.picks.removeAll { it.first == d.id }
                        else state.picks += d.id to state.pickLevel
                        state.touch()
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WikiIcon(
                    path = HsrData.assetPath(d.icon),
                    width = 40.dp, height = 40.dp,
                    placeholderText = d.name.take(1),
                    shape = RoundedCornerShape(8.dp)
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, color = if (picked) Accent else TextPrimary, fontSize = 12.sp)
                    Text(
                        "$rank · 基础速度 ${String.format(Locale.US, "%.0f", rawSpd)} · 韧性 ${String.format(Locale.US, "%.0f", rawTough)}",
                        color = TextSecondary, fontSize = 10.sp
                    )
                }
                if (picked) Text("已选", color = Accent, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun DummyEnemyTab(state: EnemySetupState) {
    var countText by remember { mutableStateOf(state.dummyCount.toString()) }
    var levelText by remember { mutableStateOf(state.dummyLevel.toString()) }
    var spdText by remember { mutableStateOf(state.dummySpd.toInt().toString()) }
    Text("木桩：固定血量、不还手，用于伤害窗口测试。", color = TextSecondary, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.OutlinedTextField(
            value = countText,
            onValueChange = { s ->
                if (s.length <= 1 && s.all { it.isDigit() }) {
                    countText = s
                    s.toIntOrNull()?.let { state.dummyCount = it.coerceIn(1, 5); state.touch() }
                }
            },
            singleLine = true,
            label = { Text("数量", fontSize = 11.sp) },
            modifier = Modifier.weight(1f)
        )
        androidx.compose.material3.OutlinedTextField(
            value = levelText,
            onValueChange = { s ->
                if (s.length <= 3 && s.all { it.isDigit() }) {
                    levelText = s
                    s.toIntOrNull()?.let { state.dummyLevel = it.coerceIn(1, 120); state.touch() }
                }
            },
            singleLine = true,
            label = { Text("等级", fontSize = 11.sp) },
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(6.dp))
    androidx.compose.material3.OutlinedTextField(
        value = spdText,
        onValueChange = { s ->
            if (s.length <= 3 && s.all { it.isDigit() }) {
                spdText = s
                s.toIntOrNull()?.let { state.dummySpd = it.coerceIn(1, 300).toDouble(); state.touch() }
            }
        },
        singleLine = true,
        label = { Text("速度", fontSize = 11.sp) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CustomEnemyTab(state: EnemySetupState) {
    var name by remember { mutableStateOf("") }
    var levelText by remember { mutableStateOf("80") }
    var spdText by remember { mutableStateOf("100") }
    var hpText by remember { mutableStateOf("100000") }
    var atkText by remember { mutableStateOf("1000") }
    var toughText by remember { mutableStateOf("100") }
    Text("自定义敌人：手填基础属性，用于测试。", color = TextSecondary, fontSize = 11.sp)
    if (state.customs.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        for (c in state.customs.toList()) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${c.name}  Lv.${c.level} 速度 ${AxisEngine.fmtAv(c.spd)}",
                    color = Accent, fontSize = 12.sp, modifier = Modifier.weight(1f)
                )
                Text(
                    "移除", color = Danger, fontSize = 11.sp,
                    modifier = Modifier.clickable {
                        state.customs.remove(c); state.touch()
                    }.padding(4.dp)
                )
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.OutlinedTextField(
            value = name, onValueChange = { name = it }, singleLine = true,
            placeholder = { Text("名称", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
        androidx.compose.material3.OutlinedTextField(
            value = levelText,
            onValueChange = { s -> if (s.length <= 3 && s.all { it.isDigit() }) levelText = s },
            singleLine = true,
            placeholder = { Text("等级", fontSize = 12.sp) },
            modifier = Modifier.width(72.dp)
        )
    }
    Spacer(Modifier.height(4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.OutlinedTextField(
            value = spdText,
            onValueChange = { s -> if (s.length <= 5 && s.all { it.isDigit() || it == '.' }) spdText = s },
            singleLine = true,
            placeholder = { Text("速度", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
        androidx.compose.material3.OutlinedTextField(
            value = hpText,
            onValueChange = { s -> if (s.length <= 10 && s.all { it.isDigit() }) hpText = s },
            singleLine = true,
            placeholder = { Text("生命", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.material3.OutlinedTextField(
            value = atkText,
            onValueChange = { s -> if (s.length <= 10 && s.all { it.isDigit() }) atkText = s },
            singleLine = true,
            placeholder = { Text("攻击", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
        androidx.compose.material3.OutlinedTextField(
            value = toughText,
            onValueChange = { s -> if (s.length <= 5 && s.all { it.isDigit() }) toughText = s },
            singleLine = true,
            placeholder = { Text("韧性", fontSize = 12.sp) },
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(6.dp))
    MiniAction("添加自定义敌人", enabled = true) {
        val lv = levelText.toIntOrNull()?.coerceIn(1, 120) ?: 80
        val spd = spdText.toDoubleOrNull()?.coerceIn(1.0, 999.0) ?: 100.0
        val hp = hpText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 100000.0
        val atk = atkText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 1000.0
        val tough = toughText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 100.0
        state.customs += AxisEnemy(
            id = "custom_${state.customs.size + 1}",
            name = name.trim().ifBlank { "自定义敌人 ${state.customs.size + 1}" },
            level = lv, spd = spd, hp = hp, atk = atk, def = 100.0 + lv * 10.0,
            toughness = tough, weakness = emptyList(), resistance = emptyMap(), effectRes = 0.0,
            isElite = true,
            icon = "/modules/honkai-star-rail/assets/enemies/baaf012991b425a6.webp"
        )
        state.touch()
    }
}

@Composable
fun AxisScreen(
    repo: WikiRepository,
    rosterStore: RosterStore,
    teamStore: TeamStore,
    axisSaveStore: AxisSaveStore,
    initialTeamId: String? = null,
    initialMemberIds: List<String> = emptyList(),
    openManualPick: Boolean = false,
    onBack: () -> Unit
) {
    HsrReady2 {
        val ctx = LocalContext.current.applicationContext
        val editor = remember { TeamEditorState(rosterStore, teamStore, initialTeamId, initialMemberIds, openManualPick) }
        var tSel by remember { mutableStateOf(0) }
        var manualMode by remember { mutableStateOf(false) }
        var showSpeed by remember { mutableStateOf(false) }
        var showSave by remember { mutableStateOf(false) }
        var ovTarget by remember { mutableStateOf<Pair<Int, Int>?>(null) }
        var overrides by remember { mutableStateOf(mapOf<String, ActKind>()) }
        var targetOverrides by remember { mutableStateOf(mapOf<String, Int>()) }
        var showReport by remember { mutableStateOf(false) }
        val enemySetup = remember { EnemySetupState() }

        val modes = modeList()
        // 模式不再单独占一排：选关卡时按原版规则由关卡决定，其余敌人用「敌人」里选的模式
        val derivedModeId = enemySetup.stageDrivenModeId()
        val activeModeId = derivedModeId ?: enemySetup.manualModeId
        val modeIdx = modes.indexOfFirst { it.id == activeModeId }.let { if (it >= 0) it else 0 }
        val mode = modes.getOrElse(modeIdx) { modes[0] }
        LaunchedEffect(mode.id) { if (tSel > mode.maxT) tSel = mode.maxT }
        val manualTeam = editor.manualTeam
        val team = editor.team
        val memberIssues = ArrayList<String>()
        // 槽位 -> (轴成员, 实际用于计算的配装数据)；角色仓库没录入的图鉴角色（如从「我见奇旅」带过来）
        // 用 Lv.80 满突破、未配装的基础数据兜底，不能直接丢掉
        val memberPairs = ArrayList<Pair<AxisMember, RosterCharacter>>()
        team?.slots?.forEachIndexed { i, id ->
            val cid = id ?: return@forEachIndexed
            val rc = rosterStore.get(cid)
            val applied: RosterCharacter
            if (rc == null) {
                val def = HsrData.character(cid)
                if (def == null) {
                    memberIssues += "$cid（未收录的角色，已跳过）"
                    return@forEachIndexed
                }
                applied = RosterCharacter(
                    id = cid, level = 80,
                    promotion = (def.promotions.size - 1).coerceAtLeast(0)
                )
                memberIssues += "${def.name}：角色仓库未录入，按 Lv.80 未配装的基础属性计算"
            } else {
                val b = team.builds.getOrNull(i)?.let { bid -> rc.builds.firstOrNull { it.id == bid } }
                applied = if (b != null) rc.applyBuild(b) else rc
            }
            val m = AxisEngine.memberOf(applied)
            if (m == null) {
                memberIssues += (HsrData.character(cid)?.name ?: cid) + "（角色数据未收录，已从轴中跳过）"
            } else {
                memberPairs += m to applied
            }
        }
        val members = memberPairs.map { it.first }
        val panels: List<PanelResult?> = remember(memberPairs) {
            memberPairs.map { runCatching { HsrPanel.compute(it.second) }.getOrNull() }
        }
        val enemyInfo = enemySetup.resolve()
        val enemies = enemyInfo.enemies
        val hasElation = members.any { it.pathName == "欢愉" }
        val events: List<AxisEvent> = remember(members, modeIdx, tSel, overrides, targetOverrides, enemyInfo.waves, panels, hasElation) {
            val maxAv = mode.totalAv(tSel)
            val player = AxisEngine.buildAuto(members, mode, tSel) { i, tn -> overrides["$i-$tn"] }
            val merged = WaveBattle.merge(
                player = player,
                waves = enemyInfo.waves,
                panels = panels,
                members = members,
                mode = mode,
                maxAv = maxAv,
                targetOf = { ev ->
                    val idx = targetOverrides["${ev.memberIdx}-${ev.turnNo}"] ?: 0
                    enemies.getOrNull(idx) ?: enemies.firstOrNull()
                }
            )
            val extra = if (hasElation) AxisEngine.ahaEvents(mode, tSel) else emptyList()
            if (extra.isEmpty()) merged
            else (merged + extra).sortedWith(compareBy<AxisEvent> { it.av }.thenBy { if (it.enemyIdx >= -2) 1 else 0 })
        }
        val damageReport = remember(events, members, panels, enemies, targetOverrides) {
            computeDamageReport(events, members, panels, enemies, targetOverrides)
        }

        Column(Modifier.fillMaxSize().background(AppBg)) {
            ScreenTopBar("行动轴", onBack = onBack, trailing = {
                TextButton(onClick = { showSpeed = true }) {
                    Text("配速", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            })
            Column(Modifier.pagePadding()) {
                PageHeading("ACTION ORDER", "行动轴", "编队、排轴与配速求解在同一页完成。")
                Spacer(Modifier.height(12.dp))
            }
            // 编队编辑区已移入行动轴：直接在这里放人、切配装、切/建编队
            TeamEditorCard(repo, rosterStore, editor)
            if (memberIssues.isNotEmpty()) {
                Text(
                    memberIssues.joinToString("；"),
                    color = Gold, fontSize = 11.sp, lineHeight = 16.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.pagePadding().padding(vertical = 2.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            // 自动轴 / 手动排轴：同一页内切换，作为一个整体
            Row(
                Modifier.fillMaxWidth().pagePadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterTab("自动轴", !manualMode) { manualMode = false }
                FilterTab("手动排轴", manualMode) { manualMode = true }
            }
            Spacer(Modifier.height(6.dp))
            if (manualMode) {
                ManualAxisPanel(
                    repo = repo,
                    members = members,
                    mode = mode,
                    initialPreLog = overrides.entries.joinToString(",") { "${it.key}:${it.value.name}" }.ifBlank { null },
                    enemyLabel = enemyInfo.label,
                    enemyDetail = enemyInfo.detail,
                    enemies = enemies,
                    onOpenEnemyPicker = { enemySetup.showPicker = true }
                )
            } else {
            // 敌人
            Row(
                Modifier.fillMaxWidth().pagePadding()
                    .clip(RoundedCornerShape(10.dp)).background(AppSurfaceHi)
                    .clickable { enemySetup.showPicker = true }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "敌人：" + enemyInfo.label,
                        color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium
                    )
                    if (enemyInfo.enemies.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (e in enemyInfo.enemies.distinctBy { it.id }.take(8)) {
                                WikiIcon(
                                    path = HsrData.assetPath(e.icon),
                                    width = 26.dp, height = 26.dp,
                                    placeholderText = e.name.take(1),
                                    shape = RoundedCornerShape(6.dp)
                                )
                            }
                            if (enemyInfo.waves.size > 1) {
                                Text("共 ${enemyInfo.waves.size} 波", color = Dim, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterVertically))
                            }
                        }
                    }
                    if (enemyInfo.detail.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            enemyInfo.detail,
                            color = TextSecondary, fontSize = 11.sp, maxLines = 3, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(10.dp))

            Spacer(Modifier.height(4.dp))

            // T 数
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).pagePadding(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(mode.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("轮次", color = TextSecondary, fontSize = 12.sp)
                for (t in 0..mode.maxT) {
                    val sel = t == tSel
                    Text(
                        "${t}T",
                        color = if (sel) Color.White else TextPrimary,
                        fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (sel) Accent else AppSurfaceHi)
                            .clickable { tSel = t }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Text("总 ${AxisEngine.fmtAv(mode.totalAv(tSel))} AV", color = Dim, fontSize = 11.sp)
            }
            Text(
                "专属机制：希儿 战技+25%速 · 布洛妮娅/星期日 战技拉条100% · 花火 50% · 知更鸟 终结技全队立即行动",
                color = Dim, fontSize = 10.sp, modifier = Modifier.pagePadding().padding(vertical = 2.dp)
            )

            if (members.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("还没有可用的队伍", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("点上方编队里的 4 个位置直接选人（也可点「手动」一次选 4 名），\n角色需先在「角色」里录入，这里会按角色面板速度自动排出行动轴。", color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp)
                }
            } else {
                // 轴
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(start = pagePadding(), end = pagePadding(), top = 2.dp, bottom = 12.dp)
                ) {
                    var lastCycle = -1
                    itemsIndexed(events) { _, ev ->
                        if (ev.cycle != lastCycle) {
                            lastCycle = ev.cycle
                            val start = if (ev.cycle == 0) 0.0 else mode.totalAv(ev.cycle - 1)
                            Text(
                                "第 ${ev.cycle} 轮  ${AxisEngine.fmtAv(start)} ~ ${AxisEngine.fmtAv(mode.totalAv(ev.cycle))} AV",
                                color = TextSecondary, fontSize = 11.sp,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                        }
                        val dmgText: String? = if (ev.enemyName != null) null else {
                            val p = panels.getOrNull(ev.memberIdx)
                            val m = members.getOrNull(ev.memberIdx)
                            val target = enemies.getOrNull(targetOverrides["${ev.memberIdx}-${ev.turnNo}"] ?: 0)
                                ?: enemies.firstOrNull()
                            if (p != null && m != null && target != null) {
                                val lv = m.skillLevels[when (ev.kind) {
                                    ActKind.BASIC -> "basic"
                                    ActKind.SKILL -> "skill"
                                    ActKind.ULT -> "ult"
                                }] ?: 1
                                val d = DamageCalc.expected(p, m.element, m.charId, m.level, ev.kind, lv, target)
                                if (d > 0.0) "≈" + String.format(Locale.US, "%,d", Math.round(d)) else null
                            } else null
                        }
                        AxisRow(repo, members, ev, dmgText) {
                            if (ev.kind != ActKind.ULT) ovTarget = ev.memberIdx to ev.turnNo
                        }
                    }
                    item { Spacer(Modifier.height(6.dp)) }
                }

                // 底部操作
                Row(
                    Modifier.fillMaxWidth().pagePadding().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "${events.size} 次行动 · 点一行可改招/目标",
                        color = Dim, fontSize = 11.sp, modifier = Modifier.weight(1f)
                    )
                    MiniAction("步骤球", enabled = events.isNotEmpty()) {
                        AxisStepOverlayService.start(ctx, buildAxisSteps(events, members))
                    }
                    MiniAction("伤害报表", enabled = true) { showReport = true }
                    MiniAction("保存轴", enabled = true) { showSave = true }
                }
            }
            }
        }

        // 逐动改招
        ovTarget?.let { (mi, tno) ->
            val m = members.getOrNull(mi)
            if (m != null) {
                val cur = overrides["$mi-$tno"]
                val curTgt = targetOverrides["$mi-$tno"] ?: 0
                AlertDialog(
                    onDismissRequest = { ovTarget = null },
                    title = { Text("改招：${m.name} 第 ${tno + 1} 次行动") },
                    text = {
                        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                            Text(
                                "当前：" + (cur?.label ?: "默认（战技优先）"),
                                color = TextSecondary, fontSize = 13.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniAction("普攻", enabled = true) {
                                    overrides = overrides + ("$mi-$tno" to ActKind.BASIC); ovTarget = null
                                }
                                MiniAction("战技", enabled = true, gold = cur == ActKind.SKILL) {
                                    overrides = overrides + ("$mi-$tno" to ActKind.SKILL); ovTarget = null
                                }
                                MiniAction("恢复默认", enabled = cur != null || targetOverrides.containsKey("$mi-$tno")) {
                                    overrides = overrides - "$mi-$tno"
                                    targetOverrides = targetOverrides - "$mi-$tno"
                                    ovTarget = null
                                }
                            }
                            if (enemies.size > 1) {
                                Spacer(Modifier.height(10.dp))
                                Text("技能目标", color = TextSecondary, fontSize = 12.sp)
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for ((ei, e) in enemies.withIndex()) {
                                        MiniAction(e.name.take(8), enabled = true, gold = ei == curTgt) {
                                            targetOverrides = targetOverrides + ("$mi-$tno" to ei)
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { ovTarget = null }) { Text("关闭", color = Accent) } }
                )
            }
        }

        if (showSave) {
            var name by remember { mutableStateOf("") }
            var savedVer by remember { mutableStateOf(0) }
            var shareOpen by remember { mutableStateOf(false) }
            var shareCode by remember { mutableStateOf("") }
            var importOpen by remember { mutableStateOf(false) }
            var importText by remember { mutableStateOf("") }
            var importErr by remember { mutableStateOf<String?>(null) }
            var cardMsg by remember { mutableStateOf<String?>(null) }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val saved = remember(savedVer) { axisSaveStore.items.toList() }
            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
            AlertDialog(
                onDismissRequest = { showSave = false },
                title = { Text("保存 / 读取行动轴") },
                text = {
                    Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.OutlinedTextField(
                                value = name, onValueChange = { if (it.length <= 12) name = it },
                                singleLine = true,
                                placeholder = { Text("轴名称（可留空）", fontSize = 13.sp) },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            MiniAction("保存当前轴", enabled = true) {
                                val ovs = overrides.mapValues { it.value.name }
                                axisSaveStore.add(
                                    name,
                                    if (editor.teamId == MANUAL_TEAM_ID) null else editor.teamId,
                                    modeIdx, tSel, ovs,
                                    editor.manualTeam?.slots?.mapNotNull { it } ?: emptyList(),
                                    targetOverrides.mapValues { it.value.toString() }
                                )
                                name = ""; savedVer++
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            MiniAction("生成分享码", enabled = true) {
                                shareCode = AxisSaveStore.encode(
                                    SavedAxis(
                                        "",
                                        name.ifBlank { "分享轴" },
                                        if (editor.teamId == MANUAL_TEAM_ID) null else editor.teamId,
                                        modeIdx, tSel, overrides.mapValues { it.value.name },
                                        editor.manualTeam?.slots?.mapNotNull { it } ?: emptyList(),
                                        targetOverrides.mapValues { it.value.toString() }
                                    )
                                )
                                shareOpen = true
                            }
                            MiniAction("导入分享码", enabled = true) {
                                importText = ""; importErr = null; importOpen = true
                            }
                            MiniAction("生成分享卡", enabled = true, gold = true) {
                                val lines2 = events.take(90).map { ev ->
                                    if (ev.enemyName != null) {
                                        val tag = when (ev.enemyIdx) {
                                            -2 -> "额外回合 · 笑点+20"
                                            -3 -> "进入下一波"
                                            else -> "敌方行动"
                                        }
                                        "${AxisEngine.fmtAv(ev.av)} AV   ${ev.enemyName}  $tag"
                                    } else {
                                        val m = members.getOrNull(ev.memberIdx)
                                        "${AxisEngine.fmtAv(ev.av)} AV   ${m?.name ?: "?"}  ${ev.kind.label}   能量${ev.energyAfter.toInt()}/${m?.energyMax ?: 0}"
                                    }
                                }
                                cardMsg = saveAxisShareCard(
                                    ctx,
                                    "行动轴 · ${team?.name ?: "队伍"}",
                                    "${mode.name} · ${tSel}T · 总 ${AxisEngine.fmtAv(mode.totalAv(tSel))} AV · 共 ${events.size} 次行动",
                                    lines2
                                )?.let { "已保存分享卡：$it" } ?: "生成失败（需要 Android 10+ 存储权限）"
                            }
                        }
                        cardMsg?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, color = if (it.startsWith("已保存")) Accent else com.gameshelper.app.ui.theme.Danger, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        if (saved.isEmpty()) Text("还没有保存过轴。", color = Dim, fontSize = 12.sp)
                        for (a in saved) {
                            val tm = if (a.memberIds.isNotEmpty()) "手动队伍"
                                    else teamStore.teams.firstOrNull { it.id == a.teamId }?.name ?: "未知队伍"
                            val md = modes.getOrNull(a.modeIdx)?.shortName ?: "模式"
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (a.memberIds.isNotEmpty()) {
                                            editor.manualSlots.clear()
                                            editor.manualSlots.addAll(a.memberIds.take(4))
                                            while (editor.manualSlots.size < 4) editor.manualSlots.add(null)
                                            editor.teamId = MANUAL_TEAM_ID
                                        } else if (a.teamId != null) {
                                            editor.teamId = a.teamId
                                        }
                                        editor.teamVer++
                                        enemySetup.manualModeId = modes.getOrNull(a.modeIdx)?.id ?: "moc"
                                        enemySetup.touch()
                                        tSel = a.t
                                        overrides = a.overrides.mapNotNull { (k, v) ->
                                            val kind = ActKind.entries.firstOrNull { it.name == v } ?: return@mapNotNull null
                                            k to kind
                                        }.toMap()
                                        targetOverrides = a.targets.mapNotNull { (k, v) ->
                                            v.toIntOrNull()?.let { k to it }
                                        }.toMap()
                                        showSave = false
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(a.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text("$tm · $md · ${a.t}T" + if (a.overrides.isNotEmpty()) " · 改招${a.overrides.size}处" else "", color = TextSecondary, fontSize = 11.sp)
                                }
                                Text(
                                    "删除", color = com.gameshelper.app.ui.theme.Danger, fontSize = 12.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                                        .clickable { axisSaveStore.remove(a.id); savedVer++ }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSave = false }) { Text("关闭", color = Accent) } }
            )

            if (shareOpen) {
                AlertDialog(
                    onDismissRequest = { shareOpen = false },
                    title = { Text("轴分享码") },
                    text = {
                        Column {
                            Text(shareCode, color = TextPrimary, fontSize = 12.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, lineHeight = 18.sp)
                            Spacer(Modifier.height(8.dp))
                            Text("把这段「FFX1:…」发给对方，在「导入分享码」里粘贴即可套用（队伍按队伍 ID 对应，没有该队伍时会沿用当前队伍）。", color = TextSecondary, fontSize = 11.sp, lineHeight = 17.sp)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            clip.setText(androidx.compose.ui.text.AnnotatedString(shareCode))
                            shareOpen = false
                        }) { Text("复制", color = Accent) }
                    },
                    dismissButton = { TextButton(onClick = { shareOpen = false }) { Text("关闭", color = TextSecondary) } }
                )
            }
            if (importOpen) {
                AlertDialog(
                    onDismissRequest = { importOpen = false },
                    title = { Text("导入分享码") },
                    text = {
                        Column {
                            androidx.compose.material3.OutlinedTextField(
                                value = importText, onValueChange = { importText = it; importErr = null },
                                placeholder = { Text("粘贴 FFX1: 开头的分享码", fontSize = 13.sp) },
                                modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp)
                            )
                            importErr?.let { Spacer(Modifier.height(6.dp)); Text(it, color = com.gameshelper.app.ui.theme.Danger, fontSize = 12.sp) }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val a = AxisSaveStore.decode(importText)
                            if (a == null) importErr = "分享码无法识别，请确认复制完整"
                            else {
                                axisSaveStore.items.add(a); axisSaveStore.save()
                                savedVer++; importOpen = false
                            }
                        }) { Text("导入", color = Accent) }
                    },
                    dismissButton = { TextButton(onClick = { importOpen = false }) { Text("取消", color = TextSecondary) } }
                )
            }
        }

        TeamEditorDialogs(repo, rosterStore, teamStore, editor)

        if (showReport) {
            DamageReportDialog(damageReport) { showReport = false }
        }

        if (enemySetup.showPicker) {
            EnemyPickerDialog(enemySetup) { enemySetup.showPicker = false }
        }

        if (showSpeed) {
            SpeedPlanDialog(members, onDismiss = { showSpeed = false })
        }
    }
}

@Composable
private fun AxisRow(repo: WikiRepository, members: List<AxisMember>, ev: AxisEvent, damageText: String? = null, onClick: (() -> Unit)? = null) {
    if (ev.enemyName != null) {
        val aha = ev.enemyIdx == -2
        val wave = ev.enemyIdx == -3
        val tint = when {
            aha -> Gold
            wave -> Accent
            else -> com.gameshelper.app.ui.theme.Danger
        }
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (aha) Gold.copy(alpha = 0.08f)
                    else if (wave) Accent.copy(alpha = 0.07f)
                    else Color.Transparent
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(AxisEngine.fmtAv(ev.av), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(48.dp))
            if (wave) {
                Text("⇄", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else if (aha) {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(tint))
            } else if (ev.enemyIcon.isNotBlank()) {
                WikiIcon(
                    path = HsrData.assetPath(ev.enemyIcon),
                    width = 22.dp, height = 22.dp,
                    placeholderText = ev.enemyName?.take(1) ?: "敌",
                    shape = RoundedCornerShape(6.dp)
                )
            } else {
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(tint.copy(alpha = 0.75f)))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                ev.enemyName ?: "敌人", color = tint, fontSize = 13.sp,
                fontWeight = if (aha || wave) FontWeight.SemiBold else FontWeight.Normal,
                modifier = if (wave) Modifier.weight(1f) else Modifier
            )
            if (!wave) {
                Spacer(Modifier.width(6.dp))
                Text(if (aha) "额外回合 · 固定计入 20 笑点" else "敌方行动", color = Dim, fontSize = 11.sp)
            }
        }
        return
    }
    val m = members.getOrNull(ev.memberIdx) ?: return
    val color = MEMBER_COLORS[ev.memberIdx % MEMBER_COLORS.size]
    val isUlt = ev.kind == ActKind.ULT
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isUlt) Gold.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(AxisEngine.fmtAv(ev.av), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(48.dp))
        val iconChar = HsrData.character(m.charId)
        WikiIcon(
            path = iconChar?.let { repo.characterIcon(it.name) } ?: "",
            modifier = Modifier.border(1.dp, color, RoundedCornerShape(7.dp)),
            width = 24.dp, height = 24.dp,
            placeholderText = m.name,
            shape = RoundedCornerShape(7.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(m.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(6.dp))
        Text(
            ev.kind.label, color = if (isUlt) Gold else TextSecondary, fontSize = 12.sp,
            fontWeight = if (isUlt) FontWeight.SemiBold else FontWeight.Normal
        )
        if (damageText != null) {
            Text(damageText, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(6.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            "能量 ${ev.energyAfter.toInt()}/${m.energyMax}  战技点 ${ev.spAfter}",
            color = Dim, fontSize = 11.sp
        )
    }
}

// ==================== 配速浮窗 ====================

@Composable
private fun SpeedPlanDialog(members: List<AxisMember>, onDismiss: () -> Unit) {
    val modes = modeList()
    var modeIdx by remember { mutableStateOf(0) }
    var charIdx by remember { mutableStateOf(0) }
    var needActions by remember { mutableStateOf(4) }
    val mode = modes.getOrElse(modeIdx) { modes[0] }
    val curSpd = members.getOrNull(charIdx)?.spd

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("配速求解") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                if (members.isNotEmpty()) {
                    Text("选择角色", color = TextSecondary, fontSize = 11.sp)
                    Spacer(Modifier.height(3.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((i, m) in members.withIndex()) {
                            val sel = i == charIdx
                            Text(
                                "${m.name} ${AxisEngine.fmtAv(m.spd)}速",
                                color = if (sel) Color.White else TextPrimary, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) Accent else AppSurfaceHi)
                                    .clickable { charIdx = i }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for ((i, m) in modes.withIndex()) {
                        FilterTab(m.shortName, i == modeIdx) { modeIdx = i }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("目标行动次数", color = TextSecondary, fontSize = 12.sp)
                    MiniAction("－", enabled = needActions > 1) { needActions-- }
                    Text("$needActions 动", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    MiniAction("＋", enabled = needActions < 12) { needActions++ }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "按 AV = 10000 / 速度 反推：在截止前达成 $needActions 次行动所需最低速度（不计拉条/额外回合/加速）。",
                    color = Dim, fontSize = 11.sp, lineHeight = 17.sp
                )
                Spacer(Modifier.height(8.dp))
                for (t in 0..mode.maxT) {
                    val totalAv = mode.totalAv(t)
                    val req = Math.ceil(10000.0 * needActions / totalAv * 10.0 - 1e-9) / 10.0
                    val canNow = curSpd?.let { (it * totalAv / 10000.0 + 1e-9).toInt() }
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${t}T · ${AxisEngine.fmtAv(totalAv)} AV", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text("需要 ${String.format(Locale.US, "%.1f", req)} 速", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (curSpd != null) {
                            val diff = req - curSpd
                            val diffText = when {
                                diff > 0.05 -> "还差 ${String.format(Locale.US, "%.1f", diff)} 速"
                                diff < -0.05 -> "已超 ${String.format(Locale.US, "%.1f", -diff)} 速"
                                else -> "刚好达标"
                            }
                            Text(
                                String.format(Locale.US, "当前 %.1f 速可行动 %d 次 · %s", curSpd, canNow ?: 0, diffText),
                                color = if (diff > 0.05) Danger else TextSecondary, fontSize = 11.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(1.dp))
                }
                if (mode.avPool != null) {
                    Text("末日幻影按 2000 行动值计分：速度越高，同轮行动次数越多。", color = Dim, fontSize = 11.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = Accent) } }
    )
}

// ==================== 手动排轴 ====================

@Composable
private fun ManualAxisPanel(
    repo: WikiRepository,
    members: List<AxisMember>,
    mode: HsrMode,
    initialPreLog: String? = null,
    enemyLabel: String = "",
    enemyDetail: String = "",
    enemies: List<AxisEnemy> = emptyList(),
    onOpenEnemyPicker: () -> Unit = {}
) {
    val ctx = LocalContext.current.applicationContext
    // 已做选择：索引 -> 动作（普攻/战技/终结技）；从自动轴改招后缀接力
    var log by remember { mutableStateOf(preLogToChoices(members, mode, initialPreLog)) }
    var firstMembers by remember { mutableStateOf(true) }
    LaunchedEffect(members) {
        if (firstMembers) firstMembers = false
        else if (log.isNotEmpty()) log = emptyList()
    }

        val enemyEvs: List<AxisEvent> = remember(enemies, mode) { EnemyDb.enemyEvents(enemies, mode, mode.totalAv(mode.maxT)) }

        // 由 log 重放得到当前状态（敌人按时间自动推进到下一个我方决策点）
        class State(val sim: AxisSim, val events: List<AxisEvent>, val pending: Int, val finished: Boolean)
        val state: State? = remember(log, members, enemyEvs) {
            if (members.isEmpty()) return@remember null
            val sim = AxisSim(members, mode)
            val evs = ArrayList<AxisEvent>()
            for ((idx, kind) in log) {
                if (kind == ActKind.ULT) evs += sim.takeUlt(idx)
                else evs += sim.takeTurn(idx, kind)
            }
            val p = sim.nextIdx()
            val maxAv = mode.totalAv(mode.maxT)
            val finished = sim.nextAv[p] > maxAv + 1e-9
            val limit = if (finished) maxAv + 1e-9 else sim.nextAv[p] - 1e-9
            val merged = (evs + enemyEvs.filter { it.av <= limit })
                .sortedWith(compareBy<AxisEvent> { it.av }.thenBy { if (it.enemyIdx >= 0) 1 else 0 })
            State(sim, merged, p, finished)
        }
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().pagePadding().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("手动排轴 · 逐动选择", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                val stepList = state?.let { buildAxisSteps(it.events, members) }.orEmpty()
                if (stepList.isNotEmpty()) {
                    MiniAction("步骤球", enabled = true) { AxisStepOverlayService.start(ctx, stepList) }
                    Spacer(Modifier.width(6.dp))
                }
                if (log.isNotEmpty()) {
                    MiniAction("撤销", enabled = true) { log = log.dropLast(1) }
                    Spacer(Modifier.width(6.dp))
                    MiniAction("重置", enabled = true) { log = emptyList() }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (members.isEmpty() || state == null) {
                Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("还没有可用的队伍", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("点上方编队里的 4 个位置直接选人（也可点「手动」一次选 4 名），\n角色需先在「角色」里录入。", color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp)
                }
            } else {
            val st = state

            // 敌人
            Row(
                Modifier.fillMaxWidth().pagePadding().padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp)).background(AppSurfaceHi)
                    .clickable { onOpenEnemyPicker() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "敌人：$enemyLabel",
                        color = TextPrimary, fontSize = 12.sp
                    )
                    if (enemies.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (e in enemies.distinctBy { it.id }.take(8)) {
                                WikiIcon(
                                    path = HsrData.assetPath(e.icon),
                                    width = 24.dp, height = 24.dp,
                                    placeholderText = e.name.take(1),
                                    shape = RoundedCornerShape(6.dp)
                                )
                            }
                        }
                    }
                    if (enemyDetail.isNotBlank()) {
                        Text(
                            enemyDetail,
                            color = TextSecondary, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(6.dp))

            // 当前状态摘要
            val sim = st.sim
            Row(Modifier.fillMaxWidth().pagePadding(), verticalAlignment = Alignment.CenterVertically) {
                Text("${mode.name} · 手动排轴", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("战技点 ${sim.sp}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(6.dp))

            val simNow = st.sim
            val pending = st.pending
            val pm = members[pending]
            if (st.finished) {
                Column(Modifier.fillMaxWidth().pagePadding().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("本轮已打完（总 ${AxisEngine.fmtAv(mode.totalAv(mode.maxT))} AV）", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text("可以撤销重新选择，或重置。", color = TextSecondary, fontSize = 12.sp)
                }
            } else {

            // 当前等待决策
            Column(
                Modifier.fillMaxWidth().pagePadding()
                    .clip(RoundedCornerShape(12.dp)).background(AppSurfaceHi)
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val pmChar = HsrData.character(pm.charId)
                    WikiIcon(
                        path = pmChar?.let { repo.characterIcon(it.name) } ?: "",
                        width = 30.dp, height = 30.dp,
                        placeholderText = pm.name,
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("轮到 ${pm.name}", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("AV ${AxisEngine.fmtAv(simNow.nextAv[pending])}", color = TextSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "能量 ${simNow.energy[pending].toInt()}/${pm.energyMax} · 速度 ${AxisEngine.fmtAv(pm.spd)}",
                    color = TextSecondary, fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniAction("普攻", enabled = true) { log = log + (pending to ActKind.BASIC) }
                    MiniAction("战技", enabled = simNow.sp > 0) { log = log + (pending to ActKind.SKILL) }
                    MiniAction("终结技", enabled = simNow.canUlt(pending), gold = true) { log = log + (pending to ActKind.ULT) }
                }
                // 其他角色可插大
                val others = members.indices.filter { it != pending && simNow.canUlt(it) }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("可插入终结技：", color = TextSecondary, fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in others) {
                            MiniAction("${members[i].name}·终结技", enabled = true, gold = true) {
                                log = log + (i to ActKind.ULT)
                            }
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(8.dp))

            // 已发生的行动
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(start = pagePadding(), end = pagePadding(), bottom = 24.dp)
            ) {
                itemsIndexed(st.events) { _, ev -> AxisRow(repo, members, ev) }
            }
            }
        }
}

/** 把行动轴的逐动改招（"成员-回合:技能"）按时间顺序还原成手动排轴的初始选择序列 */
private fun preLogToChoices(members: List<AxisMember>, mode: HsrMode, preLog: String?): List<Pair<Int, ActKind>> {
    if (preLog.isNullOrBlank() || members.isEmpty()) return emptyList()
    val map = HashMap<String, ActKind>()
    for (part in preLog.split(",")) {
        val kv = part.split(":")
        if (kv.size != 2) continue
        val k = ActKind.entries.firstOrNull { it.name == kv[1] } ?: continue
        map[kv[0]] = k
    }
    if (map.isEmpty()) return emptyList()
    val sim = AxisSim(members, mode)
    val out = ArrayList<Pair<Int, ActKind>>()
    val maxAv = mode.totalAv(mode.maxT)
    var guard = 0
    while (guard++ < 300) {
        val idx = sim.nextIdx()
        if (sim.nextAv[idx] > maxAv + 1e-9) break
        val want = map["$idx-${sim.turnCounts[idx]}"] ?: break
        val act = if (want == ActKind.SKILL && sim.sp > 0) ActKind.SKILL else ActKind.BASIC
        sim.takeTurn(idx, act)
        out += idx to act
    }
    return out
}

@Composable
private fun MiniAction(label: String, enabled: Boolean, gold: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        color = when {
            !enabled -> Dim
            gold -> Gold
            else -> Accent
        },
        fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (gold) Gold.copy(alpha = 0.08f) else Accent.copy(alpha = 0.06f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}
