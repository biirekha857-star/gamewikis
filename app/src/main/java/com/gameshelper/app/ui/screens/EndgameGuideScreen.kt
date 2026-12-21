package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.EndgameData
import com.gameshelper.app.hsr.EnemyDb
import com.gameshelper.app.hsr.HsrEnemyDef
import com.gameshelper.app.hsr.HsrStage
import com.gameshelper.app.hsr.HsrStageFloor
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun EndgameGuideScreen(
    onBack: () -> Unit,
    onOpenAxis: () -> Unit,
    onOpenOdyssey: () -> Unit
) {
    val ctx = LocalContext.current.applicationContext
    var ready by remember { mutableStateOf(EnemyDb.isLoaded) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            if (!EnemyDb.isLoaded) EnemyDb.ensure(ctx)
            EndgameData.ensure(ctx)
        }
        ready = EnemyDb.isLoaded
    }
    var mode by remember { mutableStateOf("moc") }
    var stageId by remember { mutableStateOf<String?>(null) }

    val modes = remember(ready) { EnemyDb.stageModeNames.keys.filter { EnemyDb.liveStages(it).isNotEmpty() } }
    val stages = remember(mode, ready) { if (!ready) emptyList() else EnemyDb.liveStages(mode) }
    val stage = stages.firstOrNull { it.id == stageId } ?: stages.lastOrNull()
    val turbulence = if (stage != null) EndgameData.turbulence(mode, stage.id) else ""
    val floors = remember(stage) { stage?.floors?.filter { !it.name.contains("星启") } ?: emptyList() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
    ) {
        item { ScreenTopBar("高难关卡", onBack = onBack) }
        item {
            PageHeading("ENDGAME", "高难关卡", "当期机制、敌人弱点与配队入口。")
            Spacer(Modifier.height(16.dp))
        }
        if (!ready) {
            item {
                EditorialCard {
                    Text("正在加载关卡数据…", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                }
            }
            return@LazyColumn
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                modes.forEach { mk ->
                    FilterTab(EnemyDb.stageModeName(mk), selected = mk == mode, onClick = { mode = mk; stageId = null })
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (stage == null) {
            item {
                EditorialCard {
                    Text("该玩法暂无当期关卡数据。", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                }
            }
            return@LazyColumn
        }
        item {
            if (stages.size > 1) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    stages.forEach { s ->
                        FilterTab(s.name, selected = s.id == stage.id, onClick = { stageId = s.id })
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            EditorialCard(radius = 15.dp) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "${EnemyDb.stageModeName(mode)} · ${stage.name}",
                        color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                    if (turbulence.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text("关卡机制", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(3.dp))
                        Text(turbulence, color = TextPrimary, fontSize = 12.sp, lineHeight = 19.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionPill("去行动轴配队", Modifier.weight(1f), onOpenAxis)
                ActionPill("去我见奇旅", Modifier.weight(1f), onOpenOdyssey)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "共 ${floors.size} 层 · 点击下方查看敌人与弱点",
                color = Dim, fontSize = 10.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        items(floors, key = { it.id }) { floor ->
            FloorCard(mode, stage, floor)
            Spacer(Modifier.height(9.dp))
        }
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                "关卡数据来自资料包（enemy_stages / enemies）；敌人弱点按该半场全部波次汇总；配队请结合当期机制与角色仓库。",
                color = Dim, fontSize = 11.sp, lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun ActionPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AccentSoft)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FloorCard(modeKey: String, stage: HsrStage, floor: HsrStageFloor) {
    EditorialCard(radius = 14.dp) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    EnemyDb.floorDisplayName(stage, floor),
                    color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (floor.halves.size > 1) {
                    Text("${floor.halves.size} 个半场", color = Dim, fontSize = 10.sp)
                }
            }
            floor.halves.forEachIndexed { hi, half ->
                val labels = EnemyDb.halfLabels(modeKey, floor)
                val label = labels.getOrElse(hi) { "第 ${hi + 1} 半场" }
                val names = LinkedHashSet<String>()
                val weak = LinkedHashSet<String>()
                val defs = LinkedHashMap<String, HsrEnemyDef>()
                half.waves.forEach { wave ->
                    wave.forEach { id ->
                        val d = EnemyDb.monsters[id] ?: return@forEach
                        names += d.name
                        defs.putIfAbsent(d.name, d)
                        d.weakness.forEach { w -> weak += w }
                    }
                }
                Column(Modifier.padding(top = 7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            label,
                            color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(44.dp)
                        )
                        Text(
                            if (weak.isEmpty()) "弱点 —" else "弱点 " + weak.joinToString(" / ") { EndgameData.elementName(it) },
                            color = TextSecondary, fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Spacer(Modifier.width(44.dp))
                        Text(
                            if (names.isEmpty()) "暂无敌人信息" else names.joinToString("、"),
                            color = TextPrimary, fontSize = 12.sp, lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (defs.isNotEmpty()) {
                        Row(
                            Modifier.padding(start = 44.dp, top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            defs.values.take(8).forEach { d ->
                                WikiIcon(
                                    path = d.icon,
                                    width = 28.dp, height = 28.dp,
                                    placeholderText = d.name.take(1),
                                    shape = RoundedCornerShape(7.dp),
                                    contentDescription = d.name
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
