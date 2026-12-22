package com.gameshelper.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.ArchiveRecord
import com.gameshelper.app.hsr.ArchiveTarget
import com.gameshelper.app.hsr.HsrCommunityData
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.ScoreVideo
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.ui.components.EmptyStateCard
import com.gameshelper.app.ui.components.FilterTab
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.SearchField
import com.gameshelper.app.ui.components.rememberPagePadding
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary

// ==================== 攻略视频 ====================

@Composable
fun ScoreVideosScreen(
    rosterStore: RosterStore,
    teamStore: TeamStore,
    onBack: () -> Unit,
    onPlay: ((ScoreVideo) -> Unit)? = null
) {
    HsrReady2 {
        val ctx = LocalContext.current
        val videos = remember { HsrCommunityData.videos.toList() }
        var kind by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf("") }
        var period by remember { mutableStateOf("") }
        var query by remember { mutableStateOf("") }
        var teamSel by remember { mutableStateOf<String?>(null) }

        val kinds = remember { videos.map { it.kind }.filter { it.isNotBlank() }.distinct() }
        val modes = remember { videos.map { it.mode }.filter { it.isNotBlank() }.distinct() }
        val periods = remember { videos.map { it.period }.filter { it.isNotBlank() }.distinct().sortedDescending() }

        val team = teamSel?.let { id -> teamStore.teams.firstOrNull { it.id == id } }
        val teamIds = team?.slots?.filterNotNull()?.toSet() ?: emptySet()
        val teamNames = teamIds.mapNotNull { HsrData.character(it)?.name }.toSet()

        val filtered = remember(kind, mode, period, query, teamSel, videos) {
            videos.filter { v ->
                (kind.isBlank() || v.kind == kind) &&
                    (mode.isBlank() || v.mode == mode) &&
                    (period.isBlank() || v.period == period) &&
                    (query.isBlank() || v.title.contains(query, true) || v.upName.contains(query, true) || v.stage.contains(query, true)) &&
                    (team == null || v.lineup.any { it.id in teamIds || it.name in teamNames })
            }
        }

        val pad = rememberPagePadding()
        Column(Modifier.fillMaxSize().background(AppBg)) {
            ScreenTopBar("攻略视频", onBack = onBack)
            Column(Modifier.fillMaxWidth().padding(horizontal = pad)) {
                PageHeading("GUIDES", "攻略视频", "按类型、模式与期数筛选，点击跳转 B 站。")
                Spacer(Modifier.height(12.dp))
                SearchField(query, { query = it }, "搜索标题 / UP主 / 关卡")
                Spacer(Modifier.height(8.dp))
                FilterRow(listOf("" to "全部类型") + kinds.map { it to it }, kind) { kind = it }
                FilterRow(listOf("" to "全部模式") + modes.map { it to it }, mode) { mode = it }
                FilterRow(listOf("" to "全部期数") + periods.map { it to "$it 期" }, period) { period = it }
                if (teamStore.teams.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("只看编队", color = Dim, fontSize = 10.sp)
                        FilterTab("全部", teamSel == null) { teamSel = null }
                        for (t in teamStore.teams) {
                            FilterTab(t.name, teamSel == t.id) { teamSel = if (teamSel == t.id) null else t.id }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("共 ${filtered.size} 条 · 点击卡片在浏览器打开（需联网）", color = Dim, fontSize = 11.sp)
            }
            Spacer(Modifier.height(4.dp))
            if (filtered.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = pad).padding(top = 12.dp)) {
                    EmptyStateCard("没有符合条件的视频", "换个筛选条件或清空搜索词再试。")
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(start = pad, end = pad, top = 4.dp, bottom = 24.dp)
                ) {
                    items(filtered, key = { it.bvid + "|" + it.title }) { v ->
                        VideoCard(v) {
                            if (onPlay != null) onPlay(v) else openBilibili(ctx, v.bvid)
                        }
                    }
                }
            }
        }
    }
}

private fun openBilibili(ctx: android.content.Context, bvid: String) {
    runCatching {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.bilibili.com/video/$bvid"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }.onFailure {
        Toast.makeText(ctx, "无法打开浏览器，视频号：$bvid", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun VideoCard(v: ScoreVideo, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .clip(RoundedCornerShape(15.dp)).background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(15.dp))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(v.kind, Accent)
            Spacer(Modifier.width(4.dp))
            Badge(v.mode, Gold)
            Spacer(Modifier.width(4.dp))
            val score = buildList {
                if (v.gold.isNotBlank()) add(v.gold)
                v.cycles?.let { add("${it}轮") }
                v.av?.let { add("$it AV") }
            }.joinToString(" · ")
            if (score.isNotBlank()) Text(score, color = Accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("${v.period}期", color = Dim, fontSize = 10.sp)
        }
        Spacer(Modifier.height(5.dp))
        Text(v.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp)
        Spacer(Modifier.height(3.dp))
        Text("${v.upName} · ${v.date} · ${v.stage}", color = TextSecondary, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(5.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (c in v.lineup) {
                Column(
                    Modifier.width(48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WikiIcon(
                        path = HsrData.characterIconPath(id = c.id, name = c.name),
                        width = 34.dp, height = 34.dp,
                        placeholderText = c.name,
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(c.name, color = TextSecondary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (c.eidolon > 0) Text("${c.eidolon}魂", color = Dim, fontSize = 8.sp)
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text, color = color, fontSize = 9.sp,
        modifier = Modifier.clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    )
}

@Composable
private fun FilterRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for ((id, label) in options) {
            FilterTab(label, selected == id) { onSelect(id) }
        }
    }
}

// ==================== 角色顶分 ====================

@Composable
fun RecordsScreen(
    rosterStore: RosterStore,
    teamStore: TeamStore,
    onBack: () -> Unit
) {
    HsrReady2 {
        val ctx = LocalContext.current
        val targets = remember { HsrCommunityData.targets.toList() }
        var mode by remember { mutableStateOf("") }
        var season by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("") }
        var targetIdx by remember { mutableStateOf(0) }

        val modes = remember { targets.map { it.mode }.filter { it.isNotBlank() }.distinct() }
        val seasons = remember { targets.map { it.season }.filter { it.isNotBlank() }.distinct().sortedDescending() }
        val categories = remember { targets.map { it.category }.filter { it.isNotBlank() }.distinct() }

        val matched = targets.filter { t ->
            (mode.isBlank() || t.mode == mode) &&
                (season.isBlank() || t.season == season) &&
                (category.isBlank() || t.category == category)
        }
        LaunchedEffect(mode, season, category) { targetIdx = 0 }
        val target = matched.getOrNull(targetIdx.coerceIn(0, (matched.size - 1).coerceAtLeast(0)))

        val pad = rememberPagePadding()
        Column(Modifier.fillMaxSize().background(AppBg)) {
            ScreenTopBar("角色顶分", onBack = onBack, trailing = {
                TextButton(onClick = {
                    Toast.makeText(ctx, "数据来自 The Herta 快照（离线）", Toast.LENGTH_SHORT).show()
                }) { Text("数据来源", color = Accent, fontSize = 12.sp) }
            })
            Column(Modifier.fillMaxWidth().padding(horizontal = pad)) {
                PageHeading("TOP RECORDS", "角色顶分", "看看别人怎么配队，一键存成自己的编队。")
                Spacer(Modifier.height(8.dp))
                FilterRow(listOf("" to "全部模式") + modes.map { it to it }, mode) { mode = it }
                FilterRow(listOf("" to "全部期数") + seasons.map { it to "${it}期" }, season) { season = it }
                FilterRow(listOf("" to "全部定位") + categories.map { it to it }, category) { category = it }
                if (matched.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for ((i, t) in matched.withIndex()) {
                            FilterTab(t.stage, i == targetIdx.coerceIn(0, matched.lastIndex)) { targetIdx = i }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (target == null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = pad).padding(top = 12.dp)) {
                    EmptyStateCard("没有符合条件的顶分样本", "换个模式 / 期数 / 定位再试。")
                }
            } else {
                TargetHeader(target, pad)
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(start = pad, end = pad, top = 4.dp, bottom = 24.dp)
                ) {
                    items(target.records.size) { idx ->
                        val rec = target.records[idx]
                        ArchiveRecordCard(rec) {
                            val slots = rec.lineup.map { findCharIdByName(it.name) }
                            val ids = slots.filterNotNull()
                            if (ids.isEmpty()) {
                                Toast.makeText(ctx, "这份阵容的角色在本地资料里都没找到", Toast.LENGTH_SHORT).show()
                            } else {
                                val team = teamStore.addTeam(
                                    "顶分·${rec.group.take(10)}",
                                    List(4) { i -> slots.getOrNull(i) }
                                )
                                teamStore.setActive(team.id)
                                Toast.makeText(ctx, "已存入编队：${team.name}（${ids.size} 人）", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetHeader(t: ArchiveTarget, pad: androidx.compose.ui.unit.Dp = 20.dp) {
    Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 6.dp)) {
        Text(
            "${t.mode} · ${t.season}期 · ${t.stage} · ${t.category}",
            color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp
        )
        Text(
            "共 ${t.records.size} 份阵容样本 · 总样本 ${t.totalRuns} 次" + if (t.archivedAt.isNotBlank()) " · 采集于 ${t.archivedAt}" else "",
            color = TextSecondary, fontSize = 10.sp
        )
    }
}

@Composable
private fun ArchiveRecordCard(rec: ArchiveRecord, onSaveTeam: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .clip(RoundedCornerShape(15.dp)).background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(15.dp))
            .padding(horizontal = 13.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(rec.group, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${rec.tag} · ${rec.runsInGroup} 次", color = Accent, fontSize = 10.sp)
        }
        Spacer(Modifier.height(5.dp))
        for (c in rec.lineup) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                WikiIcon(
                    path = HsrData.characterIconPath(name = c.name),
                    width = 30.dp, height = 30.dp,
                    placeholderText = c.name,
                    shape = RoundedCornerShape(7.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        if (c.eidolon > 0) {
                            Spacer(Modifier.width(4.dp))
                            Text("E${c.eidolon}", color = Accent, fontSize = 10.sp)
                        }
                    }
                    val lcIcon = HsrData.lightconeList.firstOrNull { it.name == c.lightcone }?.let { HsrData.assetPath(it.icon) } ?: ""
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (lcIcon.isNotBlank()) {
                            WikiIcon(
                                path = lcIcon,
                                width = 22.dp, height = 22.dp,
                                placeholderText = c.lightcone.take(1),
                                shape = RoundedCornerShape(5.dp),
                                fit = true
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            if (c.lightcone.isBlank()) "未佩戴光锥" else "${c.lightcone}${if (c.superimposition > 0) " 叠${c.superimposition}" else ""}",
                            color = TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "限定 ${rec.ltd} 金 · 常驻 ${rec.std} 金" + if (rec.date.isNotBlank()) " · ${rec.date}" else "",
                color = Dim, fontSize = 10.sp, modifier = Modifier.weight(1f)
            )
            Text(
                "存入编队", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .background(Accent.copy(alpha = 0.08f))
                    .clickable { onSaveTeam() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

private fun findCharIdByName(name: String): String? = HsrData.characterByName(name)?.id
