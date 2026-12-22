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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.PanelResult
import com.gameshelper.app.hsr.RosterLightcone
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import java.util.Locale
import com.gameshelper.app.ui.components.pagePadding

private val CORE_STATS = listOf("hp", "atk", "def", "spd", "critRate", "critDmg", "breakEffect", "ehr", "err", "healBoost")

@Composable
fun BuildCompareScreen(
    onBack: () -> Unit,
    rosterStore: RosterStore
) {
    val chars = remember { rosterStore.characters.values.toList().sortedByDescending { it.level } }
    var charId by remember { mutableStateOf<String?>(null) }
    val rc = chars.firstOrNull { it.id == charId } ?: chars.firstOrNull()

    if (rc == null) {
        Column(Modifier.fillMaxSize().background(AppBg)) {
            ScreenTopBar("配装对比", onBack = onBack)
            Column(Modifier.padding(20.dp)) {
                PageHeading("COMPARE", "配装对比", "光锥、叠影与配装方案的属性差异。")
                Spacer(Modifier.height(18.dp))
                EditorialCard {
                    Text(
                        "还没有录入角色。先在「我的角色」添加角色后再来对比。",
                        color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
        return
    }

    val ch = HsrData.character(rc.id)
    val basePanel = remember(rc) { runCatching { HsrPanel.compute(rc) }.getOrNull() }

    // 叠影提升
    val lc = rc.lightcone
    val lcData = lc?.let { HsrData.lightcone(it.id) }
    val superMax = remember(rc) {
        if (lc == null || lcData == null || basePanel == null) null
        else runCatching { HsrPanel.compute(rc.copy(lightcone = lc.copy(superimpose = 5))) }.getOrNull()
    }

    // 方案对比
    val builds = rc.builds
    var aBuildIdx by remember(rc.id) { mutableStateOf(0) }
    var bBuildIdx by remember(rc.id) { mutableStateOf(1.coerceAtMost((builds.size - 1).coerceAtLeast(0))) }
    val buildPanels = remember(rc) {
        builds.map { b -> runCatching { HsrPanel.compute(rc.applyBuild(b)) }.getOrNull() }
    }

    // 光锥对比候选：当前佩戴 + 推荐光锥
    val coneIds = remember(rc.id) {
        val list = ArrayList<String>()
        rc.lightcone?.id?.let { list += it }
        list += ch?.recommendedCones.orEmpty()
        ch?.signatureCone?.let { list += it }
        list.distinct().filter { HsrData.lightcone(it) != null }
    }
    var coneA by remember(rc.id) { mutableStateOf<String?>(null) }
    var coneB by remember(rc.id) { mutableStateOf<String?>(null) }
    val pickA = coneA?.takeIf { it in coneIds } ?: coneIds.getOrNull(0)
    val pickB = coneB?.takeIf { it in coneIds && it != pickA } ?: coneIds.firstOrNull { it != pickA }
    val panelForCone: (String?) -> PanelResult? = { id ->
        if (id == null) null
        else runCatching { HsrPanel.compute(rc.copy(lightcone = RosterLightcone(id = id, level = 80, promotion = 6, superimpose = 1))) }.getOrNull()
    }
    val panelA = remember(pickA, rc) { panelForCone(pickA) }
    val panelB = remember(pickB, rc) { panelForCone(pickB) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = pagePadding(), end = pagePadding(), top = 4.dp, bottom = 32.dp)
    ) {
        item { ScreenTopBar("配装对比", onBack = onBack) }
        item {
            PageHeading("COMPARE", "配装对比", "光锥、叠影与配装方案的属性差异。")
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
                        width = 40.dp, height = 40.dp,
                        placeholderText = ch?.name ?: rc.id,
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(ch?.name ?: rc.id, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Lv.${rc.level} · 晋阶 ${rc.promotion} · 星魂 ${rc.eidolon}",
                            color = TextSecondary, fontSize = 11.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (basePanel == null) {
            item {
                EditorialCard {
                    Text("当前配装数据不完整，无法计算面板。", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                }
            }
        } else {
            // ---------- 叠影提升 ----------
            item {
                SectionCaption("叠影提升", "光锥叠影 ${lc?.superimpose ?: "—"} → 5 的面板变化")
                if (lc == null || lcData == null || superMax == null) {
                    EditorialCard {
                        Text("未佩戴可识别的光锥，无法测算叠影提升。", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                    }
                } else if (lc.superimpose >= 5) {
                    EditorialCard {
                        Text("「${lcData.name}」已满叠影（叠 5）。", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                    }
                } else {
                    EditorialCard(radius = 14.dp) {
                        Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                            CompareTable(basePanel, superMax, "叠 ${lc.superimpose}", "叠 5")
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }

            // ---------- 方案对比 ----------
            if (builds.size >= 2) {
                item {
                    SectionCaption("配装方案对比", "从已保存的方案里选两套比较")
                    val aIdx = aBuildIdx.coerceIn(0, builds.lastIndex)
                    val bIdx = bBuildIdx.coerceIn(0, builds.lastIndex)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        builds.forEachIndexed { i, b ->
                            FilterTab("A · ${b.name}", selected = i == aIdx, onClick = { aBuildIdx = i })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        builds.forEachIndexed { i, b ->
                            FilterTab("B · ${b.name}", selected = i == bIdx, onClick = { bBuildIdx = i })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val pa = buildPanels.getOrNull(aIdx)
                    val pb = buildPanels.getOrNull(bIdx)
                    if (pa != null && pb != null) {
                        EditorialCard(radius = 14.dp) {
                            Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                                CompareTable(pa, pb, builds[aIdx].name, builds[bIdx].name)
                            }
                        }
                    } else {
                        EditorialCard {
                            Text("方案面板计算失败。", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }

            // ---------- 光锥对比 ----------
            if (coneIds.size >= 2 && panelA != null && panelB != null) {
                item {
                    SectionCaption("光锥对比", "同为 Lv.80 · 叠 1，比较面板属性（不含非数值型技能效果）")
                    ConePicker("光锥 A", coneIds, pickA) { coneA = it }
                    Spacer(Modifier.height(6.dp))
                    ConePicker("光锥 B", coneIds, pickB) { coneB = it }
                    Spacer(Modifier.height(10.dp))
                    if (pickA == pickB) {
                        EditorialCard {
                            Text("A、B 为同一把光锥，请为其中一个换一把。", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                        }
                    } else {
                        EditorialCard(radius = 14.dp) {
                            Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                                CompareTable(panelA, panelB, HsrData.lightcone(pickA ?: "")?.name ?: "A", HsrData.lightcone(pickB ?: "")?.name ?: "B")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCaption(title: String, sub: String) {
    Text(title, color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp))
    Text(sub, color = Dim, fontSize = 10.sp, modifier = Modifier.padding(start = 2.dp, top = 2.dp, bottom = 7.dp))
}

@Composable
private fun ConePicker(label: String, ids: List<String>, selected: String?, onPick: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(46.dp))
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            ids.forEach { id ->
                val name = HsrData.lightcone(id)?.name ?: id
                FilterTab(name, selected = id == selected, onClick = { onPick(id) })
            }
        }
    }
}

@Composable
private fun CompareTable(a: PanelResult, b: PanelResult, aLabel: String, bLabel: String) {
    Column {
        Row(Modifier.padding(vertical = 4.dp)) {
            Text("属性", color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1.2f))
            Text(aLabel, color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(bLabel, color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("差值", color = Dim, fontSize = 10.sp, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
        }
        Hairline()
        CORE_STATS.forEach { s ->
            val va = a.total(s)
            val vb = b.total(s)
            val d = vb - va
            val changed = kotlin.math.abs(d) >= 1e-6
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(HsrStats.NAMES[s] ?: s, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1.2f))
                Text(a.display(s), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text(b.display(s), color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text(
                    if (!changed) "—" else deltaText(s, d),
                    color = if (!changed) Dim else if (d > 0) Accent else Gold,
                    fontSize = 12.sp,
                    fontWeight = if (changed) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(0.9f),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

private fun deltaText(stat: String, d: Double): String = when {
    stat == "spd" -> String.format(Locale.US, "%+.1f", d)
    stat in HsrStats.FLOORED -> String.format(Locale.US, "%+d", Math.round(d))
    else -> String.format(Locale.US, "%+.1f%%", d * 100)
}
