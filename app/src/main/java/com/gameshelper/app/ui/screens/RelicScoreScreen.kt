package com.gameshelper.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.RelicScoring
import com.gameshelper.app.hsr.RosterCharacter
import com.gameshelper.app.hsr.RosterRelic
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.SoftIcon
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiBuild
import com.gameshelper.app.wiki.WikiLoadout
import com.gameshelper.app.wiki.WikiRepository
import java.util.Locale

private data class CharRelicSummary(
    val rc: RosterCharacter,
    val name: String,
    val buildCount: Int,
    val equipped: List<RosterRelic>,
    val avgScore: Double?,
    val bestGrade: String?
)

/** 刷取建议：推荐套装 + 主词条 + 副词条优先级。 */
private data class SetAdvice(val type: String, val name: String, val count: String, val desc: String)

private data class FarmAdvice(
    val sets: List<SetAdvice>,
    val mainStats: List<Pair<String, String>>,
    val subOrder: String,
    val source: String
)

@Composable
fun RelicScoreScreen(
    onBack: () -> Unit,
    repo: WikiRepository,
    rosterStore: RosterStore
) {
    val chars = remember { rosterStore.characters.values.toList().sortedByDescending { it.level } }
    var openCharId by remember { mutableStateOf<String?>(null) }

    AnimatedContent(
        targetState = openCharId,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(240)) { it / 6 } + fadeIn(tween(200))) togetherWith fadeOut(tween(120))
            } else {
                fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(160)))
            }
        },
        label = "relicScore"
    ) { id ->
        val opened = chars.firstOrNull { it.id == id }
        if (opened == null) {
            RelicScoreOverview(
                chars = chars,
                repo = repo,
                rosterStore = rosterStore,
                onBack = onBack,
                onOpenChar = { openCharId = it }
            )
        } else {
            RelicScoreDetail(
                rc = opened,
                repo = repo,
                rosterStore = rosterStore,
                onBack = { openCharId = null }
            )
        }
    }
}

@Composable
private fun RelicScoreOverview(
    chars: List<RosterCharacter>,
    repo: WikiRepository,
    rosterStore: RosterStore,
    onBack: () -> Unit,
    onOpenChar: (String) -> Unit
) {
    val summaries = remember(chars, rosterStore.relics.size) {
        chars.map { c ->
            val name = HsrData.character(c.id)?.name ?: c.id
            val builds = runCatching { repo.getBuilds(name) }.getOrDefault(emptyList())
            val build = builds.firstOrNull()
            val weights = build?.stats?.get("副词条")?.let { RelicScoring.parseWeights(it) }?.takeIf { it.isNotEmpty() }
                ?: RelicScoring.defaultWeights()
            val mainRec = RelicScoring.mainRecommendations(build?.stats.orEmpty())
            val equipped = c.relics.values.toList()
            val scores = equipped.mapNotNull { rel -> RelicScoring.score(rel, weights, mainRec) }
            CharRelicSummary(
                rc = c,
                name = name,
                buildCount = builds.size,
                equipped = equipped,
                avgScore = if (scores.isEmpty()) null else scores.map { it.effectiveRolls }.average(),
                bestGrade = scores.maxByOrNull { it.effectiveRolls }?.grade
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
    ) {
        item { ScreenTopBar("遗器评分", onBack = onBack) }
        item {
            PageHeading("RELIC SCORE", "遗器评分", "按角色查看配装与遗器的有效词条评分。")
            Spacer(Modifier.height(14.dp))
        }

        if (summaries.isEmpty()) {
            item {
                EditorialCard {
                    Text(
                        "还没有录入角色。先在「我的角色」添加角色后再来评分。",
                        color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            item {
                Text(
                    "共 ${summaries.size} 位角色 · 点击卡片查看评分与刷取建议",
                    color = Dim, fontSize = 10.sp,
                    modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    summaries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { s ->
                                CharRelicCard(s, Modifier.weight(1f)) { onOpenChar(s.rc.id) }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    "评分权重来自角色配装推荐的副词条顺序（无推荐时用通用输出权重）；有效词条分 S≥5 / A≥3.5 / B≥2 / C≥1。",
                    color = Dim, fontSize = 11.sp, lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun CharRelicCard(s: CharRelicSummary, modifier: Modifier = Modifier, onClick: () -> Unit) {
    EditorialCard(modifier = modifier.clickable(onClick = onClick), radius = 14.dp) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WikiIcon(
                    path = HsrData.characterIconPath(id = s.rc.id),
                    width = 44.dp, height = 44.dp,
                    placeholderText = s.name.take(1),
                    shape = RoundedCornerShape(11.dp),
                    contentDescription = s.name
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Lv.${s.rc.level}" + if (s.buildCount > 0) " · 配装 ${s.buildCount}" else " · 通用权重",
                        color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (s.equipped.isEmpty()) {
                Text("未穿戴遗器", color = Dim, fontSize = 11.sp)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val grade = s.bestGrade
                    if (grade != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (grade == "S" || grade == "A") AccentSoft else AppBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(grade, color = gradeColor(grade), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        s.avgScore?.let { "均有效 ${String.format(Locale.US, "%.1f", it)}" } ?: "已穿戴 ${s.equipped.size} 件",
                        color = TextSecondary, fontSize = 10.sp, maxLines = 1
                    )
                }
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    s.equipped.take(6).forEach { rel ->
                        val piece = HsrData.piece(rel.pieceId)
                        WikiIcon(
                            path = HsrData.relicPieceIconPath(piece),
                            width = 24.dp, height = 24.dp,
                            placeholderText = "遗",
                            shape = RoundedCornerShape(6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RelicScoreDetail(
    rc: RosterCharacter,
    repo: WikiRepository,
    rosterStore: RosterStore,
    onBack: () -> Unit
) {
    val ch = HsrData.character(rc.id)
    val chName = ch?.name ?: rc.id
    val builds = remember(rc.id) { runCatching { repo.getBuilds(chName) }.getOrDefault(emptyList()) }
    val loadout = remember(rc.id) { runCatching { repo.getLoadout(chName) }.getOrNull() }
    var buildIdx by remember { mutableStateOf(0) }
    val build = builds.getOrNull(buildIdx)
    val weights = remember(build) {
        build?.stats?.get("副词条")?.let { RelicScoring.parseWeights(it) }?.takeIf { it.isNotEmpty() }
            ?: RelicScoring.defaultWeights()
    }
    val mainRec = remember(build) { RelicScoring.mainRecommendations(build?.stats.orEmpty()) }

    // 只评分该角色自己穿戴的遗器（按部位顺序），不混入其他角色的遗器
    val rows: List<Pair<RosterRelic, RelicScoring.RelicScore?>> = remember(rc.id, buildIdx) {
        HsrStats.SLOT_ORDER.mapNotNull { slot -> rc.relics[slot] }
            .map { rel -> rel to RelicScoring.score(rel, weights, mainRec) }
    }
    val scores = rows.mapNotNull { it.second }
    val avg = if (scores.isEmpty()) null else scores.map { it.effectiveRolls }.average()

    val advice = remember(build, loadout) { buildFarmAdvice(build, loadout) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
    ) {
        item { ScreenTopBar("$chName · 遗器评分", onBack = onBack) }
        item {
            EditorialCard(radius = 15.dp) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    WikiIcon(
                        path = HsrData.characterIconPath(id = rc.id),
                        width = 46.dp, height = 46.dp,
                        placeholderText = chName.take(1),
                        shape = RoundedCornerShape(11.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(chName, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Lv.${rc.level} · 已穿戴 ${rc.relics.size} 件 · " +
                                (avg?.let { "平均有效 ${String.format(Locale.US, "%.1f", it)} 词条" } ?: "暂无可评分遗器"),
                            color = TextSecondary, fontSize = 11.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (builds.size > 1) {
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    builds.forEachIndexed { i, b ->
                        FilterTab(b.buildName, selected = i == buildIdx, onClick = { buildIdx = i })
                    }
                }
            }
        }
        item {
            EditorialCard(radius = 14.dp) {
                Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                    Text(
                        if (build != null) "评分权重：${build.buildName}" else "未找到配装推荐，使用通用输出权重",
                        color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        weights.entries.take(5).joinToString("  ·  ") { (k, w) ->
                            "${HsrStats.NAMES[k] ?: k} ${String.format(Locale.US, "%.1f", w)}"
                        },
                        color = TextPrimary, fontSize = 11.sp, lineHeight = 17.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (rows.isEmpty()) {
            item {
                EditorialCard {
                    Text(
                        "该角色还没有穿戴遗器。去「我的角色」里给他穿上，或用「米游社导入」导入配装。",
                        color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        } else {
            item {
                Text(
                    "${chName} 已穿戴 ${rows.size} 件遗器（按部位顺序）",
                    color = Dim, fontSize = 10.sp,
                    modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
                )
            }
            items(rows, key = { "${it.first.pieceId}-${it.first.level}-${it.first.mainAffix}" }) { (rel, score) ->
                Column(Modifier.animateItem()) {
                    RelicScoreCard(rel = rel, owner = "已穿戴", score = score)
                    Spacer(Modifier.height(9.dp))
                }
            }
        }

        // 刷取建议
        item {
            Spacer(Modifier.height(6.dp))
            FarmAdviceCard(advice)
            Spacer(Modifier.height(10.dp))
            Text(
                "刷取提示：隧洞遗器（头 / 手 / 躯干 / 脚）刷「侵蚀隧洞」；位面球 / 连结绳刷模拟宇宙「位面饰品提取」。",
                color = Dim, fontSize = 11.sp, lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun FarmAdviceCard(advice: FarmAdvice) {
    EditorialCard(radius = 15.dp) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SoftIcon(AppIcons.Relic, size = 28.dp)
                Spacer(Modifier.width(8.dp))
                Text("刷取建议", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(advice.source, color = Dim, fontSize = 10.sp)
            }
            Spacer(Modifier.height(10.dp))

            if (advice.sets.isNotEmpty()) {
                Text("推荐套装", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(5.dp))
                advice.sets.forEach { s ->
                    val set = HsrData.relicSets.values.firstOrNull {
                        it.name == s.name || s.name.contains(it.name) || it.name.contains(s.name)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WikiIcon(
                            path = HsrData.relicSetIconPath(set?.id),
                            width = 34.dp, height = 34.dp,
                            placeholderText = s.name.take(1),
                            shape = RoundedCornerShape(8.dp)
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.name + (if (s.count.isNotBlank()) " · ${s.count}" else ""),
                                color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (s.desc.isNotBlank()) {
                                Text(
                                    s.desc, color = TextSecondary, fontSize = 10.sp, lineHeight = 15.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(s.type, color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Hairline()
                Spacer(Modifier.height(8.dp))
            }

            if (advice.mainStats.isNotEmpty()) {
                Text("主词条推荐", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                advice.mainStats.forEach { (slot, rec) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(slot, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(52.dp))
                        Text(rec, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Hairline()
                Spacer(Modifier.height(8.dp))
            }

            if (advice.subOrder.isNotBlank()) {
                Text("副词条优先级", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(advice.subOrder, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "先凑推荐套装与主词条，再追副词条；副词条里有效词条 ≥2 条再考虑强化，强化满后有效词条少可当狗粮。",
                    color = Dim, fontSize = 10.sp, lineHeight = 15.sp
                )
            } else {
                Text(
                    "暂无该角色的配装推荐，先按通用输出权重参考；可在「我的角色 → 角色详情」查看完整配装推荐。",
                    color = Dim, fontSize = 10.sp, lineHeight = 15.sp
                )
            }
        }
    }
}

private fun buildFarmAdvice(build: WikiBuild?, loadout: WikiLoadout?): FarmAdvice {
    if (build != null) {
        val sets = build.relics.map { SetAdvice(it.type, it.name, it.count, it.desc) }
        val slots = listOf("躯干", "脚部", "位面球", "连结绳")
        val main = slots.mapNotNull { k -> build.stats[k]?.takeIf { it.isNotBlank() }?.let { k to it } }
        val sub = build.stats["副词条"].orEmpty()
        return FarmAdvice(
            sets = sets,
            mainStats = main,
            subOrder = sub,
            source = "米游社 · 角色配装推荐"
        )
    }
    // 回退：米游社开拓者笔记的遗器推荐
    val best = loadout?.relics?.maxByOrNull { it.rating }
    if (best != null) {
        val sets = listOf(
            SetAdvice("隧洞遗器", best.tunnel, "", ""),
            SetAdvice("位面饰品", best.planet, "", "")
        )
        val regex = Regex("【(.+?)】(.+)")
        val main = best.main.mapNotNull { s ->
            val m = regex.find(s) ?: return@mapNotNull null
            m.groupValues[1] to m.groupValues[2]
        }
        return FarmAdvice(sets, main, best.sub, "米游社 · 开拓者笔记")
    }
    return FarmAdvice(emptyList(), emptyList(), "", "")
}

@Composable
private fun RelicScoreCard(rel: RosterRelic, owner: String, score: RelicScoring.RelicScore?) {
    val piece = HsrData.piece(rel.pieceId)
    val setName = piece?.setId?.let { HsrData.relicSet(it)?.name } ?: "未知套装"
    val slotName = piece?.let { HsrStats.SLOT_NAMES[it.slot] } ?: piece?.slot.orEmpty()
    val mainDef = piece?.let { HsrData.mainAffixes[it.mainGroup]?.get(rel.mainAffix) }
    val mainText = mainDef?.let { "${HsrStats.typeLabel(it.type)} ${HsrStats.formatAffixValue(it.type, it.base + it.step * rel.level)}" } ?: "—"

    EditorialCard(radius = 14.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WikiIcon(
                    path = HsrData.relicPieceIconPath(piece),
                    width = 42.dp, height = 42.dp,
                    placeholderText = "遗",
                    shape = RoundedCornerShape(9.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "$setName · $slotName",
                        color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${piece?.name ?: rel.pieceId}  +${rel.level} · $owner",
                        color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        "主词条 $mainText",
                        color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                if (score != null) GradeBadge(score)
            }
            if (score != null && score.subs.isNotEmpty()) {
                Spacer(Modifier.height(7.dp))
                Text(
                    buildAnnotatedString {
                        score.subs.forEachIndexed { i, sub ->
                            if (i > 0) append("   ")
                            withStyle(
                                SpanStyle(
                                    color = if (sub.weight > 0) Accent else Dim,
                                    fontWeight = if (sub.weight > 0) FontWeight.SemiBold else FontWeight.Normal
                                )
                            ) { append("${sub.label}×${sub.count}") }
                        }
                    },
                    fontSize = 11.sp, lineHeight = 17.sp
                )
            }
            if (score != null && score.mainMatch != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    if (score.mainMatch) "主词条契合配装推荐" else "主词条与推荐不符（可留意是否需要换主词条）",
                    color = if (score.mainMatch) Accent else Gold, fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun GradeBadge(score: RelicScoring.RelicScore) {
    val badgeColor = gradeColor(score.grade)
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val scale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.7f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "badgeScale"
    )
    val shownScore by animateFloatAsState(
        targetValue = if (entered) score.effectiveRolls.toFloat() else 0f,
        animationSpec = tween(520),
        label = "scoreCount"
    )
    Column(horizontalAlignment = Alignment.End) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(8.dp))
                .background(if (score.grade == "S" || score.grade == "A") AccentSoft else AppBg)
                .padding(horizontal = 9.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(score.grade, color = badgeColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(3.dp))
        Text(
            "有效 ${String.format(Locale.US, "%.1f", shownScore)}",
            color = TextSecondary, fontSize = 10.sp
        )
        Text(score.advice, color = badgeColor, fontSize = 9.sp)
    }
}

private fun gradeColor(grade: String) = when (grade) {
    "S", "A" -> Accent
    "B" -> Gold
    else -> Dim
}
