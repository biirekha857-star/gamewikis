package com.gameshelper.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.gacha.GachaAnalyze
import com.gameshelper.app.gacha.GachaArchive
import com.gameshelper.app.gacha.GachaPoolStat
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import kotlin.math.ceil

@Composable
fun GachaPlanScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val accounts = remember { GachaArchive.loadAll(ctx) }
    var accIdx by remember { mutableStateOf(0) }
    var targetPool by remember { mutableStateOf<String?>(null) }
    var dailyText by remember { mutableStateOf("60") }
    val account = accounts.getOrNull(accIdx)
    val summary = remember(accIdx, accounts) { account?.let { GachaAnalyze.analyze(it.records) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
    ) {
        item { ScreenTopBar("抽卡规划", onBack = onBack) }
        item {
            PageHeading("GACHA PLAN", "抽卡规划", "看当前垫抽，估算到目标保底还差多少。")
            Spacer(Modifier.height(16.dp))
        }

        if (account == null || summary == null) {
            item {
                EditorialCard {
                    Text(
                        "本机还没有抽卡归档。先在「工具箱 → 抽卡分析」获取一次抽卡记录，再回来规划。",
                        color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            return@LazyColumn
        }

        if (accounts.size > 1) {
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    accounts.forEachIndexed { i, a ->
                        FilterTab(
                            "${a.game.label} · ${a.uid.ifBlank { "?" }}",
                            selected = i == accIdx,
                            onClick = { accIdx = i; targetPool = null }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        item {
            EditorialCard(radius = 15.dp) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "${account.game.label} · UID ${account.uid.ifBlank { "未知" }}",
                        color = TextSecondary, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "共 ${summary.total} 抽 · 五星 ${summary.fiveCount} 个" +
                            (summary.notLoseRate?.let { " · 小保底不歪率 ${String.format(java.util.Locale.US, "%.0f", it)}%" } ?: ""),
                        color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // ------- 当前卡池状态 -------
        item {
            Text("当前卡池状态", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
            EditorialCard(radius = 14.dp) {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    val pools = summary.pools.filter { it.total > 0 || it.currentPity > 0 }
                        .sortedBy { poolOrder(it.poolKey) }
                    if (pools.isEmpty()) {
                        Text("没有可统计的抽卡记录。", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
                    }
                    pools.forEachIndexed { i, p ->
                        PoolStateRow(p)
                        if (i != pools.lastIndex) Hairline()
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // ------- 保底规划 -------
        val upPools = summary.pools.filter { GachaAnalyze.isUpPool(it.poolKey) }
        val defaultTarget = upPools.firstOrNull { GachaAnalyze.isCharPool(it.poolKey) }?.poolKey ?: upPools.firstOrNull()?.poolKey
        val chosenKey = targetPool?.takeIf { k -> upPools.any { it.poolKey == k } } ?: defaultTarget

        item {
            Text("保底规划", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
            if (upPools.isEmpty()) {
                EditorialCard(radius = 14.dp) {
                    Text(
                        "这个账号的归档里还没有限定池记录（角色池 / 光锥池），先在「抽卡分析」拉取一次角色池记录。",
                        color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    upPools.forEach { p ->
                        FilterTab(p.shortName, selected = p.poolKey == chosenKey, onClick = { targetPool = p.poolKey })
                    }
                }
                Spacer(Modifier.height(10.dp))
                val pool = upPools.firstOrNull { it.poolKey == chosenKey }
                if (pool != null) {
                    val hard = GachaAnalyze.hardPityOf(pool.poolKey)
                    val pity = pool.currentPity.coerceAtMost(hard)
                    val last = pool.history.firstOrNull()
                    val bigGuarantee = last?.isStandard == true
                    val toFive = (hard - pity).coerceAtLeast(0)
                    val worstUp = if (bigGuarantee) toFive else toFive + hard
                    val stones = worstUp * 160
                    val daily = dailyText.toLongOrNull()?.takeIf { it > 0 } ?: 60L
                    val days = if (daily > 0) ceil(stones.toDouble() / daily).toInt() else 0

                    EditorialCard(radius = 14.dp) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                "${pool.shortName} · ${if (bigGuarantee) "大保底" else "小保底"}",
                                color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "已垫 $pity / $hard 抽" +
                                    (last?.let { " · 上次五星：${it.itemName}${if (it.isStandard) "（歪）" else "（UP）"}" } ?: " · 暂无五星记录"),
                                color = TextSecondary, fontSize = 11.sp, lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            PlanStat("距离下一个五星", "约 $toFive 抽")
                            Spacer(Modifier.height(5.dp))
                            PlanStat(
                                if (bigGuarantee) "最坏情况拿到 UP" else "最坏情况拿到 UP（歪了再吃满保底）",
                                "$worstUp 抽 · ${fmtStone(stones)} 星琼"
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("每日可攒星琼", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(96.dp))
                                OutlinedTextField(
                                    value = dailyText,
                                    onValueChange = { v -> dailyText = v.filter { it.isDigit() }.take(6) },
                                    singleLine = true,
                                    modifier = Modifier.width(96.dp),
                                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = TextPrimary)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("约需 $days 天", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("按每日实训 60 星琼估算，不含活动 / 版本更新 / 月卡收益。", color = Dim, fontSize = 10.sp, lineHeight = 15.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "说明：仅基于本机归档的抽卡记录；硬保底按角色池 90 抽、光锥池 80 抽计；大保底按「上次五星歪到常驻」判定。",
                color = Dim, fontSize = 11.sp, lineHeight = 16.sp
            )
        }
    }
}

private fun poolOrder(key: String): Int = when {
    GachaAnalyze.isCharPool(key) -> 0
    GachaAnalyze.isConePool(key) -> 1
    else -> 2
}

@Composable
private fun PoolStateRow(p: GachaPoolStat) {
    val hard = GachaAnalyze.hardPityOf(p.poolKey)
    val pity = p.currentPity.coerceAtMost(hard)
    val last = p.history.firstOrNull()
    val upPool = GachaAnalyze.isUpPool(p.poolKey)
    val big = upPool && last?.isStandard == true
    Column(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.shortName, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (upPool) {
                Text(
                    if (big) "大保底" else "小保底",
                    color = if (big) Accent else TextSecondary,
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (big) AccentSoft else AppSurfaceHi)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "已垫 $pity / $hard · 距五星约 ${(hard - pity).coerceAtLeast(0)} 抽" +
                (last?.let { " · 上次：${it.itemName}${if (it.isStandard) "（歪）" else if (upPool) "（UP）" else ""}" } ?: ""),
            color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        val targetFrac = (if (hard > 0) pity.toFloat() / hard else 0f).coerceIn(0f, 1f)
        val frac by animateFloatAsState(targetValue = targetFrac, animationSpec = tween(500), label = "pityFrac")
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(4.dp)) {
            drawRoundRect(
                color = androidx.compose.ui.graphics.Color(0xFFE7EBE7),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
            )
            if (frac > 0f) {
                drawRoundRect(
                    color = if (big) Accent else Gold,
                    size = androidx.compose.ui.geometry.Size(size.width * frac, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
                )
            }
        }
    }
}

@Composable
private fun PlanStat(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun fmtStone(v: Int): String = String.format(java.util.Locale.US, "%,d", v)
