package com.gameshelper.app.overlay

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.MainActivity
import com.gameshelper.app.gacha.GachaAnalyze
import com.gameshelper.app.gacha.GachaArchive
import com.gameshelper.app.hsr.AxisSaveStore
import com.gameshelper.app.hsr.BackupManager
import com.gameshelper.app.hsr.EndgameData
import com.gameshelper.app.hsr.EnemyDb
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.RelicScoring
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.hsr.TrainPlanCalc
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Ink
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiRepository
import java.io.File
import java.util.Locale
import kotlin.math.ceil

// ---------- 悬浮窗额外工具（养成规划 / 遗器评分 / 配装对比 / 高难关卡 / 抽卡 / 存档） ----------

@Composable
private fun ExtraChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Color(0xFFE3F5F2) else Color(0xFFF3F4F6))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            label,
            color = if (selected) Accent else TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun ExtraCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .border(1.dp, AppBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        content = content
    )
}

@Composable
private fun ExtraKV(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(84.dp))
        Text(value, color = valueColor, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ExtraScroll(maxHeight: Dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight.coerceAtLeast(120.dp))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        content = content
    )
}

@Composable
private fun ExtraOpenAppButton(ctx: android.content.Context, label: String) {
    Text(
        label, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFE3F5F2))
            .clickable {
                runCatching {
                    ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

private fun fmt(n: Double): String = String.format(Locale.US, "%,.0f", n)
private fun fmt1(n: Double): String = String.format(Locale.US, "%.1f", n)

// ---------- 养成规划 ----------

@Composable
internal fun OverlayTrainPlanTool(maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    val roster = remember { RosterStore(ctx).also { it.load() } }
    val chars = remember { roster.characters.values.sortedByDescending { it.level } }
    var charId by remember { mutableStateOf(chars.firstOrNull()?.id) }
    var target by remember { mutableStateOf(80) }

    ExtraScroll(maxHeight - 40.dp) {
        if (chars.isEmpty()) {
            Text("还没有角色。先在主应用「我的角色」录入或导入角色后再来规划。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            ExtraOpenAppButton(ctx, "打开主应用")
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chars.forEach { c ->
                    ExtraChip(HsrData.character(c.id)?.name ?: c.id, c.id == (charId ?: chars.first().id)) { charId = c.id }
                }
            }
            val rc = chars.firstOrNull { it.id == charId } ?: chars.first()
            val ch = HsrData.character(rc.id)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                WikiIcon(HsrData.characterIconPath(rc.id), width = 34.dp, height = 34.dp, placeholderText = ch?.name ?: rc.id, shape = RoundedCornerShape(8.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(ch?.name ?: rc.id, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("当前 Lv.${rc.level} · 晋阶 ${rc.promotion} · 行迹 ${if (traceDone(rc)) "已满" else "未满"}", color = TextSecondary, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("目标", color = TextSecondary, fontSize = 11.sp)
                listOf(60, 70, 80).forEach { lv ->
                    ExtraChip("Lv.$lv", target == lv) { target = lv }
                }
            }
            Spacer(Modifier.height(6.dp))
            val exp = TrainPlanCalc.expNeeded(rc.level, target)
            val books = TrainPlanCalc.booksFor(exp)
            val levelCredit = TrainPlanCalc.creditForExp(exp)
            val asc = TrainPlanCalc.ascNeeded(rc.promotion, target)
            val ascCredit = asc.sumOf { it.credit }
            var ascStag = 0; var ascLow = 0; var ascMid = 0; var ascHigh = 0
            asc.forEach { ascStag += it.stagnant; ascLow += it.mobLow; ascMid += it.mobMid; ascHigh += it.mobHigh }
            val needTrace = !traceDone(rc)
            ExtraCard {
                Text("等级 ${rc.level} → Lv.$target", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                if (exp <= 0.0) Text("已达到目标等级", color = Accent, fontSize = 11.sp)
                else {
                    ExtraKV("经验", "约 $books 本漫游指南（${fmt(exp)} 经验）")
                    ExtraKV("升级信用点", fmt(levelCredit.toDouble()))
                }
                if (asc.isNotEmpty()) {
                    ExtraKV("晋阶材料", "凝滞虚影 $ascStag · 怪物材料 $ascLow / $ascMid / $ascHigh（低/中/高）")
                    ExtraKV("晋阶信用点", fmt(ascCredit.toDouble()))
                } else if (exp > 0.0) {
                    ExtraKV("晋阶", "无需晋阶")
                }
            }
            if (needTrace) {
                ExtraCard {
                    Text("补满行迹参考（普攻/战技/终结技/天赋满级 + 全部行迹节点）", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    ExtraKV("信用点", fmt(TrainPlanCalc.TraceRef.CREDIT.toDouble()))
                    ExtraKV("稀有材料", "足迹 ${TrainPlanCalc.TraceRef.FATE} · 周本材料 ${TrainPlanCalc.TraceRef.WEEKLY}")
                    ExtraKV("命途花萼", "${TrainPlanCalc.TraceRef.TRACE_LOW} / ${TrainPlanCalc.TraceRef.TRACE_MID} / ${TrainPlanCalc.TraceRef.TRACE_HIGH}")
                    ExtraKV("怪物材料", "${TrainPlanCalc.TraceRef.MOB_LOW} / ${TrainPlanCalc.TraceRef.MOB_MID} / ${TrainPlanCalc.TraceRef.MOB_HIGH}")
                }
            }
            Text("估算口径：五星角色通用经验表，实际以游戏内为准。", color = Dim, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun traceDone(rc: com.gameshelper.app.hsr.RosterCharacter): Boolean {
    val ch = HsrData.character(rc.id) ?: return false
    val skills = listOf("basic", "skill", "ult", "talent").all { (rc.skills[it] ?: 1) >= 10 }
    val statLit = rc.traces.count { ch.statTraces.containsKey(it) }
    return skills && statLit >= ch.statTraces.size && rc.majorTraces.count { it } >= 3
}

// ---------- 遗器评分 ----------

@Composable
internal fun OverlayRelicScoreTool(repo: WikiRepository, maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    val roster = remember { RosterStore(ctx).also { it.load() } }
    val chars = remember { roster.characters.values.filter { it.relics.isNotEmpty() } }
    var charId by remember { mutableStateOf(chars.firstOrNull()?.id) }

    ExtraScroll(maxHeight - 40.dp) {
        if (chars.isEmpty()) {
            Text("还没有角色穿戴遗器。先在主应用「我的角色」穿戴遗器后再来评分。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            ExtraOpenAppButton(ctx, "打开主应用")
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chars.forEach { c ->
                    ExtraChip(HsrData.character(c.id)?.name ?: c.id, c.id == (charId ?: chars.first().id)) { charId = c.id }
                }
            }
            val rc = chars.firstOrNull { it.id == charId } ?: chars.first()
            val ch = HsrData.character(rc.id)
            val chName = ch?.name ?: rc.id
            val builds = remember(rc.id) { runCatching { repo.getBuilds(chName) }.getOrDefault(emptyList()) }
            val build = builds.firstOrNull()
            val weights = remember(build) {
                build?.stats?.get("副词条")?.let { RelicScoring.parseWeights(it) }?.takeIf { it.isNotEmpty() }
                    ?: RelicScoring.defaultWeights()
            }
            val mainRec = remember(build) { RelicScoring.mainRecommendations(build?.stats.orEmpty()) }
            val rows = remember(rc, weights, mainRec) {
                rc.relics.values.mapNotNull { rel ->
                    val piece = HsrData.piece(rel.pieceId) ?: return@mapNotNull null
                    val sc = RelicScoring.score(rel, weights, mainRec) ?: return@mapNotNull null
                    Triple(piece, rel, sc)
                }.sortedBy { HsrStats.SLOT_ORDER.indexOf(it.first.slot) }
            }
            val avg = rows.map { it.third.effectiveRolls }.average().takeIf { !it.isNaN() }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                WikiIcon(HsrData.characterIconPath(rc.id), width = 32.dp, height = 32.dp, placeholderText = chName, shape = RoundedCornerShape(8.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(chName, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("已穿戴 ${rows.size} 件 · 平均有效词条 ${avg?.let { fmt1(it) } ?: "—"}", color = TextSecondary, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            rows.forEach { (piece, _, sc) ->
                ExtraCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WikiIcon(HsrData.relicPieceIconPath(piece), width = 28.dp, height = 28.dp, placeholderText = "遗", shape = RoundedCornerShape(7.dp), fit = true)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${HsrStats.SLOT_NAMES[piece.slot] ?: piece.slot} · ${HsrData.relicSet(piece.setId)?.name ?: "未知套装"}",
                                color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(sc.advice + if (sc.mainMatch == false) " · 主词条不契合" else "", color = if (sc.grade == "S" || sc.grade == "A") Accent else TextSecondary, fontSize = 10.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(sc.grade, color = gradeColor(sc.grade), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("有效 ${fmt1(sc.effectiveRolls)}", color = TextSecondary, fontSize = 10.sp)
                        }
                    }
                    if (sc.subs.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            sc.subs.joinToString(" · ") { "${it.label}×${it.count}${if (it.weight > 0) "（有效×${fmt1(it.weight)}）" else ""}" },
                            color = Dim, fontSize = 10.sp, lineHeight = 15.sp
                        )
                    }
                }
            }
            Text("评级：S≥5 / A≥3.5 / B≥2 / C≥1 有效词条，权重来自该角色配装推荐副词条顺序。", color = Dim, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun gradeColor(g: String): Color = when (g) {
    "S" -> Accent
    "A" -> Accent
    "B" -> Color(0xFFB7791F)
    "C" -> TextSecondary
    else -> Dim
}

// ---------- 配装对比 ----------

@Composable
internal fun OverlayBuildCompareTool(maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    val roster = remember { RosterStore(ctx).also { it.load() } }
    val chars = remember { roster.characters.values.filter { it.builds.isNotEmpty() } }
    var charId by remember { mutableStateOf(chars.firstOrNull()?.id) }

    ExtraScroll(maxHeight - 40.dp) {
        if (chars.isEmpty()) {
            Text("还没有配装方案。先在主应用「我的角色」保存至少两套配装方案后再来对比。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            ExtraOpenAppButton(ctx, "打开主应用")
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chars.forEach { c ->
                    ExtraChip((HsrData.character(c.id)?.name ?: c.id) + "（${c.builds.size}套）", c.id == (charId ?: chars.first().id)) { charId = c.id }
                }
            }
            val rc = chars.firstOrNull { it.id == charId } ?: chars.first()
            val builds = rc.builds
            Spacer(Modifier.height(6.dp))
            if (builds.size < 2) {
                Text("${HsrData.character(rc.id)?.name ?: rc.id} 目前只有 ${builds.size} 套配装方案，至少需要两套才能对比。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                ExtraOpenAppButton(ctx, "去主应用添加配装方案")
            } else {
                val a = builds[0]
                val b = builds[1]
                val pa = remember(rc, a) { runCatching { HsrPanel.compute(rc.applyBuild(a)) }.getOrNull() }
                val pb = remember(rc, b) { runCatching { HsrPanel.compute(rc.applyBuild(b)) }.getOrNull() }
                Text("${HsrData.character(rc.id)?.name ?: rc.id}：${a.name} vs ${b.name}", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (pa == null || pb == null) {
                    Text("面板计算失败（配装数据不完整）。", color = Danger, fontSize = 11.sp)
                } else {
                    val core = listOf("hp", "atk", "def", "spd", "critRate", "critDmg", "breakEffect", "ehr", "err", "healBoost")
                    ExtraCard {
                        Row(Modifier.padding(bottom = 4.dp)) {
                            Text("属性", color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1.1f))
                            Text(a.name.take(6), color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            Text(b.name.take(6), color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            Text("差值", color = Dim, fontSize = 10.sp, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                        }
                        core.forEach { s ->
                            val va = pa.total(s); val vb = pb.total(s); val d = vb - va
                            val changed = kotlin.math.abs(d) >= 1e-6
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(HsrStats.NAMES[s] ?: s, color = TextPrimary, fontSize = 11.sp, modifier = Modifier.weight(1.1f), maxLines = 1)
                                Text(pa.display(s), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 1)
                                Text(pb.display(s), color = TextPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 1)
                                Text(
                                    if (!changed) "—" else when (s) {
                                        "spd" -> String.format(Locale.US, "%+.1f", d)
                                        "critRate", "critDmg", "err", "ehr", "healBoost", "breakEffect" -> String.format(Locale.US, "%+.1f%%", d * 100)
                                        else -> String.format(Locale.US, "%+,.0f", d)
                                    },
                                    color = if (!changed) Dim else if (d > 0) Accent else Color(0xFFB7791F),
                                    fontSize = 11.sp, fontWeight = if (changed) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(0.9f), textAlign = TextAlign.End, maxLines = 1
                                )
                            }
                        }
                    }
                    Text("展示该角色按保存顺序的前两套配装方案。", color = Dim, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

// ---------- 高难关卡 ----------

@Composable
internal fun OverlayEndgameTool(maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    var ready by remember { mutableStateOf(EnemyDb.isLoaded) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (!EnemyDb.isLoaded) EnemyDb.ensure(ctx)
            EndgameData.ensure(ctx)
        }
        ready = EnemyDb.isLoaded
    }
    if (!ready) {
        Text("关卡数据加载中…", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        return
    }
    val modes = remember { EnemyDb.stageModeNames.keys.filter { EnemyDb.liveStages(it).isNotEmpty() } }
    var mode by remember { mutableStateOf(modes.firstOrNull() ?: "moc") }
    val stages = remember(mode) { EnemyDb.liveStages(mode) }
    var stageId by remember(mode) { mutableStateOf(stages.firstOrNull()?.id) }
    val stage = stages.firstOrNull { it.id == stageId } ?: stages.firstOrNull()

    ExtraScroll(maxHeight - 40.dp) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            modes.forEach { mk ->
                ExtraChip(EnemyDb.stageModeName(mk), mk == mode) { mode = mk; stageId = null }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            stages.forEach { st ->
                ExtraChip(st.name, st.id == (stage?.id ?: stages.firstOrNull()?.id)) { stageId = st.id }
            }
        }
        if (stage == null) {
            Text("暂无关卡数据。", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        } else {
            val turb = EndgameData.turbulence(mode, stage.id)
            if (turb.isNotBlank()) {
                ExtraCard(Modifier.padding(top = 6.dp)) {
                    Text("当期机制", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(turb, color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
            val floors = stage.floors.filter { !it.name.contains("星启") }.ifEmpty { stage.floors }
            floors.forEach { floor ->
                ExtraCard {
                    Text(EnemyDb.floorDisplayName(stage, floor).ifBlank { floor.name }, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    val labels = EnemyDb.halfLabels(mode, floor)
                    floor.halves.forEachIndexed { hi, half ->
                        val names = LinkedHashSet<String>()
                        val weak = LinkedHashSet<String>()
                        half.waves.forEach { wave ->
                            wave.forEach { id ->
                                val d = EnemyDb.monsters[id] ?: return@forEach
                                names += d.name
                                d.weakness.forEach { w -> weak += w }
                            }
                        }
                        Column(Modifier.padding(top = 4.dp)) {
                            Text(
                                "${labels.getOrElse(hi) { "第 ${hi + 1} 队" }} · 弱点 ${if (weak.isEmpty()) "—" else weak.joinToString("/") { EndgameData.elementName(it) }}",
                                color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Medium
                            )
                            Text(names.joinToString("、").ifBlank { "暂无敌人信息" }, color = TextPrimary, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }
            Text("关卡机制来自当期数据；配队可到「行动轴 / 我见奇旅」完成。", color = Dim, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// ---------- 抽卡分析（离线归档摘要） ----------

@Composable
internal fun OverlayGachaAnalyzeTool(maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    val accounts = remember { GachaArchive.loadAll(ctx) }
    var idx by remember { mutableStateOf(0) }
    ExtraScroll(maxHeight - 40.dp) {
        if (accounts.isEmpty()) {
            Text("本机还没有抽卡记录。获取抽卡记录需要打开主应用的「抽卡分析」，用扫码 / 网页登录后同步。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            ExtraOpenAppButton(ctx, "打开抽卡分析")
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                accounts.forEachIndexed { i, a ->
                    ExtraChip("${a.game.label} ${a.uid.takeLast(4)}", i == idx) { idx = i }
                }
            }
            val acc = accounts.getOrElse(idx) { accounts.first() }
            val s = remember(acc) { GachaAnalyze.analyze(acc.records) }
            ExtraCard(Modifier.padding(top = 6.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    GStat("总抽数", "${s.total}", Modifier.weight(1f))
                    GStat("五星", "${s.fiveCount}", Modifier.weight(1f))
                    GStat("出金率", String.format(Locale.US, "%.2f%%", s.fiveRate * 100), Modifier.weight(1f))
                }
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth()) {
                    GStat("UP 五星", "${s.upCount}", Modifier.weight(1f))
                    GStat("歪常驻", "${s.standardCount}", Modifier.weight(1f))
                    GStat("不歪率", s.notLoseRate?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(5.dp))
                ExtraKV("平均出金", s.pools.filter { it.avgPullsPerFive != null }.joinToString(" · ") { "${it.shortName} ${fmt1(it.avgPullsPerFive!!)} 抽" }.ifBlank { "—" })
            }
            s.pools.filter { it.total > 0 || it.currentPity > 0 }.forEach { p ->
                ExtraCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.shortName, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${p.total} 抽 · 已垫 ${p.currentPity} 抽", color = TextSecondary, fontSize = 10.sp)
                    }
                    val last = p.history.firstOrNull()
                    if (last != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "上次五星：${last.itemName}（${last.pullsSinceLast} 抽${if (last.isStandard) "，歪" else "，UP"}）",
                            color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text("离线读取本机归档；完整榜单、按月统计与获取记录请在主应用「抽卡分析」查看。", color = Dim, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
            ExtraOpenAppButton(ctx, "打开抽卡分析")
        }
    }
}

@Composable
private fun GStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(label, color = TextSecondary, fontSize = 10.sp)
    }
}

// ---------- 抽卡规划 ----------

@Composable
internal fun OverlayGachaPlanTool(maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    val accounts = remember { GachaArchive.loadAll(ctx) }
    var accIdx by remember { mutableStateOf(0) }
    var poolKey by remember { mutableStateOf<String?>(null) }
    ExtraScroll(maxHeight - 40.dp) {
        if (accounts.isEmpty()) {
            Text("本机还没有抽卡记录。先在主应用「抽卡分析」获取一次记录，再来规划保底。", color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            ExtraOpenAppButton(ctx, "打开抽卡分析")
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                accounts.forEachIndexed { i, a ->
                    ExtraChip("${a.game.label} ${a.uid.takeLast(4)}", i == accIdx) { accIdx = i; poolKey = null }
                }
            }
            val acc = accounts.getOrElse(accIdx) { accounts.first() }
            val summary = remember(acc) { GachaAnalyze.analyze(acc.records) }
            val upPools = summary.pools.filter { GachaAnalyze.isUpPool(it.poolKey) }
            val chosen = poolKey ?: upPools.firstOrNull { GachaAnalyze.isCharPool(it.poolKey) }?.poolKey ?: upPools.firstOrNull()?.poolKey
            if (upPools.isEmpty()) {
                Text("这个账号还没有限定池记录。", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    upPools.forEach { p ->
                        ExtraChip(p.shortName, p.poolKey == chosen) { poolKey = p.poolKey }
                    }
                }
                val pool = upPools.firstOrNull { it.poolKey == chosen } ?: upPools.first()
                val hard = GachaAnalyze.hardPityOf(pool.poolKey)
                val pity = pool.currentPity.coerceAtMost(hard)
                val last = pool.history.firstOrNull()
                val big = last?.isStandard == true
                val toFive = (hard - pity).coerceAtLeast(0)
                val worstUp = if (big) toFive else toFive + hard
                val stones = worstUp * 160
                val days = ceil(stones / 60.0).toInt()
                ExtraCard(Modifier.padding(top = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${pool.shortName} · ${if (big) "大保底" else "小保底"}", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${pity}/${hard} 抽", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(3.dp))
                    ExtraKV("距下个五星", "最多 $toFive 抽")
                    ExtraKV("最坏拿 UP", "$worstUp 抽 · ${fmt(stones.toDouble())} 星琼")
                    ExtraKV("每日 60 星琼", "约 $days 天")
                    last?.let { ExtraKV("上次五星", "${it.itemName}${if (it.isStandard) "（歪，下个必为 UP）" else "（UP）"}") }
                }
                Spacer(Modifier.height(6.dp))
                Text("各卡池状态", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                upPools.forEach { p ->
                    val h = GachaAnalyze.hardPityOf(p.poolKey)
                    val pi = p.currentPity.coerceAtMost(h)
                    val la = p.history.firstOrNull()
                    val bg = la?.isStandard == true
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.shortName, color = Ink, fontSize = 11.sp, modifier = Modifier.width(64.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("垫 $pi/$h · 距五星 ${(h - pi).coerceAtLeast(0)} 抽", color = TextSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        if (bg) Text("大保底", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("按角色池 90 抽 / 光锥池 80 抽硬保底估算，每日按 60 星琼（实训），不含活动与月卡。", color = Dim, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

// ---------- 存档管理 ----------

@Composable
internal fun OverlayBackupTool(maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    val roster = remember { RosterStore(ctx).also { it.load() } }
    val teams = remember { TeamStore(ctx).also { it.load() } }
    val axis = remember { AxisSaveStore(ctx).also { it.load() } }
    var msg by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }
    val file = remember { File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "GameWIKIS-backup.json") }

    ExtraScroll(maxHeight - 40.dp) {
        ExtraCard {
            Text("当前存档", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            ExtraKV("角色 / 遗器", "${roster.characters.size} 名 / ${roster.relics.size} 件")
            ExtraKV("光锥 / 编队", "${roster.lightcones.size} 把 / ${teams.teams.size} 支")
            ExtraKV("行动轴", "${axis.items.size} 份")
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "导出备份", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Accent)
                    .clickable {
                        runCatching {
                            val txt = BackupManager.export(roster, teams, axis)
                            file.writeText(txt, Charsets.UTF_8)
                        }.onSuccess { ok = true; msg = "已导出：${file.absolutePath}" }
                            .onFailure { ok = false; msg = "导出失败：${it.message}" }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
            Text(
                "从备份恢复", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFFE3F5F2))
                    .clickable {
                        if (!file.exists()) { ok = false; msg = "还没有备份文件，请先导出一次" }
                        else runCatching {
                            BackupManager.import(file.readText(Charsets.UTF_8), roster, teams, axis)
                        }.onSuccess { r -> ok = r.startsWith("导入完成"); msg = r }
                            .onFailure { ok = false; msg = "恢复失败：${it.message}" }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        msg?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = if (ok) Accent else Danger, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "备份文件位置：${file.absolutePath}\n恢复会覆盖当前存档；需要选择任意文件导入/导出时请到主应用「存档管理」。",
            color = Dim, fontSize = 10.sp, lineHeight = 15.sp
        )
        ExtraOpenAppButton(ctx, "打开主应用存档管理")
    }
}
