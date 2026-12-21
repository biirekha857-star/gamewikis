package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.RosterCharacter
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.TrainPlanCalc
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun TrainPlanScreen(
    onBack: () -> Unit,
    rosterStore: RosterStore
) {
    val chars = remember { rosterStore.characters.values.toList().sortedByDescending { it.level } }
    var charId by remember { mutableStateOf<String?>(null) }
    var targetLevel by remember { mutableStateOf(80) }
    var fillTraces by remember { mutableStateOf(true) }
    val selected = chars.firstOrNull { it.id == charId } ?: chars.firstOrNull()

    if (selected == null) {
        Column(Modifier.fillMaxSize().background(AppBg)) {
            ScreenTopBar("养成规划", onBack = onBack)
            Column(Modifier.padding(20.dp)) {
                PageHeading("TRAINING PLAN", "养成规划", "按目标等级与行迹，估算还要练多少。")
                Spacer(Modifier.height(18.dp))
                EditorialCard {
                    Text(
                        "还没有录入角色。先在「工具箱 → 我的角色」添加或导入角色后再来规划。",
                        color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
        return
    }

    val rc = selected
    val ch = HsrData.character(rc.id)
    val exp = TrainPlanCalc.expNeeded(rc.level, targetLevel)
    val books = TrainPlanCalc.booksFor(exp)
    val levelCredit = TrainPlanCalc.creditForExp(exp)
    val ascList = TrainPlanCalc.ascNeeded(rc.promotion, targetLevel)
    val ascCredit = ascList.sumOf { it.credit }
    val ascStagnant = ascList.sumOf { it.stagnant }
    val ascLow = ascList.sumOf { it.mobLow }
    val ascMid = ascList.sumOf { it.mobMid }
    val ascHigh = ascList.sumOf { it.mobHigh }

    val skillKeys = listOf("basic" to "普攻", "skill" to "战技", "ult" to "终结技", "talent" to "天赋")
    val skillText = skillKeys.joinToString("  ·  ") { (k, label) -> "$label ${rc.skills[k] ?: 1}" }
    val statTotal = ch?.statTraces?.size ?: 0
    val statLit = rc.traces.count { ch?.statTraces?.containsKey(it) == true }
    val majorLit = rc.majorTraces.count { it }
    val skillsMaxed = skillKeys.all { (rc.skills[it.first] ?: 1) >= 10 }
    val traceDone = statLit >= statTotal && majorLit >= 3 && skillsMaxed
    val needTrace = fillTraces && !traceDone
    val traceCredit = if (needTrace) TrainPlanCalc.TraceRef.CREDIT else 0
    val totalCredit = levelCredit + ascCredit + traceCredit
    val lc = rc.lightcone
    val lcInfo = lc?.let { HsrData.lightcone(it.id) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
    ) {
        item { ScreenTopBar("养成规划", onBack = onBack) }
        item {
            PageHeading("TRAINING PLAN", "养成规划", "按目标等级与行迹，估算还要练多少。")
            Spacer(Modifier.height(16.dp))
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                chars.forEach { c ->
                    val name = HsrData.character(c.id)?.name ?: c.id
                    FilterTab(name, selected = c.id == rc.id, onClick = { charId = c.id })
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        item {
            EditorialCard(radius = 15.dp) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    WikiIcon(
                        path = HsrData.characterIconPath(id = rc.id),
                        width = 44.dp, height = 44.dp,
                        placeholderText = ch?.name ?: rc.id,
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ch?.name ?: rc.id, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Lv.${rc.level} · 晋阶 ${rc.promotion} · 星魂 ${rc.eidolon}" +
                                (ch?.let { " · ${it.elementName} · ${it.pathName}" } ?: ""),
                            color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (lc == null) "未佩戴光锥" else "光锥：${lcInfo?.name ?: lc.id} Lv.${lc.level} · 叠影 ${lc.superimpose}",
                            color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // 目标选择
        item {
            Text("目标等级", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(60, 70, 80).forEach { lv ->
                    FilterTab("Lv.$lv", selected = targetLevel == lv, onClick = { targetLevel = lv })
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("行迹目标", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                FilterTab("保持现状", selected = !fillTraces, onClick = { fillTraces = false })
                FilterTab("补满（技能 10 + 全节点）", selected = fillTraces, onClick = { fillTraces = true })
            }
            Spacer(Modifier.height(18.dp))
        }

        // 等级与晋阶
        item {
            Text("等级与晋阶", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
            EditorialCard(radius = 14.dp) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    PlanRow("当前等级", "Lv.${rc.level}")
                    Hairline()
                    PlanRow(
                        "目标等级",
                        if (targetLevel <= rc.level) "已达标（Lv.$targetLevel）" else "Lv.${rc.level} → Lv.$targetLevel"
                    )
                    Hairline()
                    PlanRow(
                        "升级经验",
                        if (exp <= 0.0) "无需补"
                        else "约 ${fmtInt(exp)}（≈ $books 本漫游指南） · 信用点 ${fmtInt(levelCredit)}"
                    )
                    Hairline()
                    PlanRow(
                        "晋阶突破",
                        if (ascList.isEmpty()) "无需补晋阶"
                        else "需补 ${ascList.size} 阶（${ascList.joinToString("、") { "${TrainPlanCalc.ascLevel(it.index)} 级" }}）\n" +
                            "凝滞虚影 ${ascStagnant} · 怪物材料 ${ascLow}/${ascMid}/${ascHigh} · 信用点 ${fmtInt(ascCredit)}"
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // 行迹
        item {
            Text("行迹与技能", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
            EditorialCard(radius = 14.dp) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    PlanRow("技能等级", skillText)
                    Hairline()
                    PlanRow("属性节点", "已点亮 $statLit / $statTotal")
                    Hairline()
                    PlanRow("额外能力", "$majorLit / 3")
                    Hairline()
                    PlanRow(
                        "补满所需",
                        when {
                            !fillTraces -> "已选保持现状，不计入"
                            traceDone -> "行迹已满"
                            else -> "信用点 ${fmtInt(TrainPlanCalc.TraceRef.CREDIT)} · 命运的足迹 ${TrainPlanCalc.TraceRef.FATE}\n" +
                                "周本材料 ${TrainPlanCalc.TraceRef.WEEKLY} · 命途花萼 ${TrainPlanCalc.TraceRef.TRACE_LOW}/${TrainPlanCalc.TraceRef.TRACE_MID}/${TrainPlanCalc.TraceRef.TRACE_HIGH}\n" +
                                "怪物材料 ${TrainPlanCalc.TraceRef.MOB_LOW}/${TrainPlanCalc.TraceRef.MOB_MID}/${TrainPlanCalc.TraceRef.MOB_HIGH}（五星参考）"
                        }
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // 光锥
        if (lc != null) {
            item {
                Text("光锥", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
                EditorialCard(radius = 14.dp) {
                    Column(Modifier.padding(horizontal = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = HsrData.lightconeIconPath(lc.id),
                                width = 30.dp, height = 40.dp,
                                placeholderText = "锥",
                                shape = RoundedCornerShape(6.dp),
                                fit = true
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(lcInfo?.name ?: lc.id, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(2.dp))
                                Text("Lv.${lc.level}/80 · 叠影 ${lc.superimpose}", color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                        Hairline()
                        PlanRow(
                            "等级差距",
                            if (lc.level >= 80) "已满级" else "还差 ${80 - lc.level} 级到 Lv.80（需光锥经验材料）"
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        // 汇总
        item {
            EditorialCard(radius = 16.dp) {
                Column(Modifier.padding(15.dp)) {
                    Text("预计还需", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "信用点 ${fmtInt(totalCredit)}",
                        color = Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "≈ $books 本漫游指南" + (if (needTrace) " · 行迹足迹 8" else "") +
                            (if (ascStagnant > 0) " · 凝滞虚影 $ascStagnant" else ""),
                        color = TextSecondary, fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "说明：按五星角色通用数值估算（四星略低）；升级经验按区间线性估算，晋阶/行迹为常见社区总表；星魂、光锥素材、遗器狗粮不计入。",
                color = Dim, fontSize = 11.sp, lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun PlanRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(70.dp))
        Text(value, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
    }
}

private fun fmtInt(v: Int): String = String.format(Locale.US, "%,d", v)
private fun fmtInt(v: Double): String = String.format(Locale.US, "%,d", v.toLong())
