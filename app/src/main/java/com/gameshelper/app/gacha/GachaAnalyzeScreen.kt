package com.gameshelper.app.gacha

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.Green
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

// ---------- 保留 App 原有白色扁平主题，仅沿用小程序的数据呈现结构 ----------
private val DeepBg = AppBg
private val DeepCard = AppSurfaceHi
private val DeepCardHi = Color(0xFFEDF0F4)
private val GoldText = Accent
private val BarRedA = Color(0xFFF6D9D9)
private val BarRedB = Color(0xFFDC2626)
private val BarGreenA = Color(0xFFD5F3E5)
private val BarGreenB = Color(0xFF059669)
private val TextWhite = TextPrimary
private val TextGrey = TextSecondary
private val TextDim = Dim

/**
 * 抽卡分析页：拿到链接后直接拉取记录并统计（一条龙，不需要跳微信小程序）。
 * 数据呈现沿用「星穹铁道小助手」小程序的结构：顶部统计 + 总结 + 分池 tabs + 彩色出金条；
 * 视觉/配色保持游戏速查原有白色扁平主题。
 */
@Composable
fun GachaAnalyzeScreen(
    url: String,
    onBack: () -> Unit,
    onWeChat: (() -> Unit)? = null,
    onReanalyze: (() -> Unit)? = null
) {
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<GachaSummary?>(null) }
    var archive by remember { mutableStateOf<GachaArchive.MergeResult?>(null) }
    var game by remember { mutableStateOf<GachaGame?>(null) }
    var poolTab by remember { mutableStateOf(0) } // 0 角色池 1 光锥池 2 常驻池 3 联动池
    var expandSummary by remember { mutableStateOf(false) }

    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(url) {
        loading = true; error = null; summary = null; archive = null
        // 抽卡物品头像需要 HSR 图鉴数据（角色/光锥 icon）
        withContext(Dispatchers.IO) { runCatching { com.gameshelper.app.hsr.HsrData.ensure(appCtx) } }
        val g = GachaFetch.gameOf(url)
        game = g
        try {
            val records = GachaFetch.fetchAll(url) { }
            // 按 UID 归档并与历史合并（重复记录按 id 去重）
            val merged = if (g != null) {
                withContext(Dispatchers.IO) { GachaArchive.mergeAndSave(appCtx, g, records) }
            } else {
                GachaArchive.MergeResult(records, records.size, records.size, records.size, "")
            }
            archive = merged
            summary = GachaAnalyze.analyze(merged.records)
        } catch (e: Exception) {
            error = e.message ?: "获取抽卡记录失败"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().background(DeepBg)) {
        ScreenTopBar(game?.label?.let { "抽卡分析 · $it" } ?: "抽卡分析", onBack = onBack, trailing = {
            TextButton(onClick = { onWeChat?.invoke() }) { Text("小程序", color = TextGrey, fontSize = 13.sp) }
        })
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            when {
                loading -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 32.dp)) {
                    CircularProgressIndicator(color = GoldText, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("正在拉取抽卡记录…", color = TextGrey, fontSize = 13.sp)
                }
                error != null -> Column(Modifier.padding(vertical = 24.dp)) {
                    Text("分析失败", color = Danger, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text(error!!, color = TextGrey, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onReanalyze?.invoke() }) { Text("重试", color = GoldText) }
                        if (onWeChat != null) TextButton(onClick = { onWeChat() }) { Text("用微信小程序分析", color = TextGrey) }
                    }
                }
                summary != null -> {
                    val s = summary!!
                    val g = game
                    // ---- 顶部：UID / 称号 + 核心数据 ----
                    if (s.uid.isNotBlank()) {
                        Text("UID:${s.uid}", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    s.fiveCount >= 10 -> "资深非酋"
                                    s.fiveCount >= 5 -> "抽卡达人"
                                    else -> "欧皇预备"
                                },
                                color = GoldText, fontSize = 26.sp, fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(DeepCard),
                            contentAlignment = Alignment.Center
                        ) { Text("?", color = Accent, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(Modifier.height(10.dp))

                    // 四个核心数据
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DeepCard).padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CoreStat(
                            if (s.notLoseRate != null) String.format(Locale.US, "%.1f%%", s.notLoseRate) else "—",
                            "小保底不歪"
                        )
                        CoreStat("${s.total}", "总抽数")
                        CoreStat(
                            s.avgPullsPerUpChar?.let { String.format(Locale.US, "%.1f抽", it) } ?: "—",
                            "每UP角色花费"
                        )
                        CoreStat(
                            s.avgPullsPerUpCone?.let { String.format(Locale.US, "%.1f抽", it) } ?: "—",
                            "每UP光锥花费"
                        )
                    }
                    Spacer(Modifier.height(14.dp))

                    // ---- 抽卡总结 ----
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(GoldText))
                        Spacer(Modifier.width(6.dp))
                        Text("抽卡总结", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DeepCard).padding(14.dp)) {
                        Text(
                            "经分析，你的 ${s.fiveCount} 个金中，包含 ${s.upCount} 个限定五星、${s.standardCount} 个常驻五星" +
                                (if (s.otherCount > 0) "、${s.otherCount} 个其他五星" else "") + "，合计如下：",
                            color = TextWhite, fontSize = 13.sp, lineHeight = 20.sp
                        )
                        archive?.let { a ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (a.addedCount > 0) {
                                    "已归档到 UID ${a.uid.ifBlank { "未知" }}：本次获取 ${a.fetchedCount} 条，新增 ${a.addedCount} 条，" +
                                        "${a.fetchedCount - a.addedCount} 条重复已合并，归档共 ${a.totalArchived} 条"
                                } else {
                                    "已归档到 UID ${a.uid.ifBlank { "未知" }}：本次获取 ${a.fetchedCount} 条均与归档重复，已合并，归档共 ${a.totalArchived} 条"
                                },
                                color = TextGrey, fontSize = 11.sp, lineHeight = 17.sp
                            )
                        }
                        if (s.pools.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "共 ${s.pools.size} 个卡池有记录 · 最高出金平均 ${(s.pools.maxOfOrNull { it.avgPullsPerFive ?: 0.0 } ?: 0.0).let { if (it > 0) String.format(Locale.US, "%.1f", it) else "—" }} 抽",
                                color = TextGrey, fontSize = 11.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    // ---- 池子 tabs ----
                    val tabs = poolTabsFor(g)
                    Row(Modifier.fillMaxWidth()) {
                        tabs.forEachIndexed { i, (label, keys) ->
                            val sel = poolTab == i
                            Column(
                                Modifier.weight(1f).clickable { poolTab = i },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    label, color = if (sel) GoldText else TextGrey, fontSize = 14.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                                Box(
                                    Modifier.width(56.dp).height(2.dp)
                                        .background(if (sel) GoldText else Color.Transparent)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    // ---- 当前 tab 的池子记录 ----
                    val curKeys = tabs.getOrNull(poolTab)?.second ?: emptyList()
                    val curPools = s.pools.filter { it.poolKey in curKeys }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DeepCard).padding(10.dp)
                    ) {
                        if (curPools.isEmpty()) {
                            Text("这个池子没有记录", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                        } else {
                            curPools.forEachIndexed { idx, p ->
                                if (idx > 0) Spacer(Modifier.height(10.dp))
                                PoolBlock(p)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "统计口径：五星按池子计算保底；UP 池里出到常驻五星记为「歪」。仅统计接口返回的记录（约近 6 个月）。",
                        color = TextDim, fontSize = 10.sp, lineHeight = 15.sp
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

private fun poolTabsFor(game: GachaGame?): List<Pair<String, List<String>>> = when (game) {
    GachaGame.GSR -> listOf(
        "角色池" to listOf("11"),
        "光锥池" to listOf("12"),
        "常驻池" to listOf("1", "2"),
        "联动池" to listOf("21", "22"),
    )
    GachaGame.YS -> listOf(
        "角色池" to listOf("301"),
        "武器池" to listOf("400"),
        "常驻池" to listOf("302"),
        "装扮池" to listOf("500"),
    )
    GachaGame.ZZZ -> listOf(
        "独家频段" to listOf("2001"),
        "音擎频段" to listOf("3001"),
        "常驻频段" to listOf("1001"),
    )
    null -> listOf(
        "角色池" to listOf("301", "2001", "11"),
        "光锥池" to listOf("400", "3001", "12"),
        "常驻池" to listOf("302", "1001", "1", "2"),
        "联动池" to listOf("21", "22"),
    )
}

@Composable
private fun CoreStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        Text(value, color = GoldText, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(label, color = TextGrey, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 一个池子的出金记录：每行一个五星 + 彩色条形（按抽数着色）。 */
@Composable
private fun PoolBlock(p: GachaPoolStat) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.poolName, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                "${p.total} 抽 · 平均 ${p.avgPullsPerFive?.let { String.format(Locale.US, "%.1f", it) } ?: "—"} 抽/金",
                color = TextGrey, fontSize = 10.sp
            )
        }
        Spacer(Modifier.height(4.dp))
        // 当前保底（垫抽）
        if (p.currentPity > 0) {
            HitBarRow(
                name = null,
                pulls = p.currentPity,
                maxPulls = GachaAnalyze.hardPityOf(p.poolKey),
                isStandard = false,
                isCurrent = true,
                sub = "已垫${p.currentPity}抽"
            )
            Spacer(Modifier.height(4.dp))
        }
        // 历史五星（按时间倒序）
        p.history.forEach { h ->
            HitBarRow(
                name = h.itemName,
                pulls = h.pullsSinceLast,
                maxPulls = GachaAnalyze.hardPityOf(p.poolKey),
                isStandard = h.isStandard,
                isCurrent = false,
                sub = "${h.pullsSinceLast}抽"
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun HitBarRow(
    name: String?, pulls: Int, maxPulls: Int,
    isStandard: Boolean, isCurrent: Boolean, sub: String
) {
    val small = pulls < maxPulls * 0.5f
    val ratio = (pulls.toFloat() / maxPulls.coerceAtLeast(1)).coerceIn(0.12f, 1f)
    // 浅色主题下的颜色：出金正常 = 浅红，早出（<50%） = 浅绿，歪 = 更深红
    val barBg = when {
        isStandard -> Color(0xFFFECACA)
        small -> Color(0xFFD1FAE5)
        else -> Color(0xFFFEE2E2)
    }
    val barFg = when {
        isStandard -> Color(0xFFB91C1C)
        small -> Green
        else -> Danger
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 头部：角色/光锥头像（HsrData 图鉴匹配），匹配不到显示名字占位
            val iconPath = name?.let { GachaIcons.iconFor(it) } ?: ""
            WikiIcon(
                path = iconPath,
                width = 44.dp, height = 30.dp,
                placeholderText = name?.take(2) ?: "垫",
                shape = RoundedCornerShape(7.dp),
                fit = true,
                contentDescription = name
            )
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f).height(30.dp)) {
                // 条形宽度按「抽数 / 硬保底」比例
                Box(
                    Modifier.fillMaxWidth(ratio).height(30.dp).clip(RoundedCornerShape(7.dp)).background(barBg)
                )
                Row(
                    Modifier.matchParentSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isCurrent) sub else "$sub${if (name != null) "  $name" else ""}",
                        color = barFg, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isStandard) Text("歪", color = Color(0xFFB91C1C), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
