package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.gameshelper.app.ui.components.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrTeam
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.ui.components.EditorialCard
import com.gameshelper.app.ui.components.EmptyStateCard
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.rememberPagePadding
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import androidx.compose.ui.graphics.Color
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.wiki.WikiRepository

@Composable
fun TeamBuilderScreen(
    repo: WikiRepository,
    rosterStore: RosterStore,
    teamStore: TeamStore,
    onBack: () -> Unit,
    onOpenAxis: (String) -> Unit
) {
    var ver by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf<HsrTeam?>(null) }
    var creating by remember { mutableStateOf(false) }
    val teams = remember(ver) { teamStore.teams.toList() }
    val pad = rememberPagePadding()

    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar("编队", onBack = onBack, trailing = {
            TextButton(onClick = { creating = true }) {
                Text("新建编队", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        })
        if (teams.isEmpty()) {
            Column(Modifier.padding(horizontal = pad)) {
                PageHeading("TEAMS", "编队", "把常用阵容存下来，一键带到行动轴。")
                Spacer(Modifier.height(18.dp))
                EmptyStateCard(
                    title = "还没有编队",
                    hint = "把「我的角色」里的角色编成 4 人队伍，存多套方案，之后可直接带到行动轴使用。",
                    actionText = "新建编队",
                    onAction = { creating = true }
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = pad, end = pad, top = 4.dp, bottom = 32.dp)
            ) {
                item {
                    PageHeading("TEAMS", "编队", "共 ${teams.size} 支 · 点击编辑，或直接带去行动轴。")
                    Spacer(Modifier.height(16.dp))
                }
                items(teams, key = { it.id }) { team ->
                    val active = team.id == teamStore.activeTeamId
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(com.gameshelper.app.ui.theme.AppSurface)
                            .clickable { editing = team }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(team.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            if (active) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "当前", color = Accent, fontSize = 11.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(AccentSoft).padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "去行动轴", color = Accent, fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onOpenAxis(team.id) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            if (!active) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "设为当前", color = Accent, fontSize = 12.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { teamStore.setActive(team.id); ver++ }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        val names = team.slots.mapIndexed { i, id ->
                            val nm = id?.let { HsrData.character(it)?.name ?: it } ?: "空位"
                            val bn = team.builds.getOrNull(i)?.let { bid -> id?.let { rosterStore.get(it)?.builds?.firstOrNull { b -> b.id == bid }?.name } }
                            if (bn != null) "$nm($bn)" else nm
                        }
                        Text(names.joinToString("  /  "), color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (creating) {
        TeamEditDialog(
            initial = null,
            repo = repo,
            rosterStore = rosterStore,
            onDismiss = { creating = false },
            onSave = { name, slots, blds ->
                teamStore.addTeam(name, slots, blds)
                creating = false; ver++
            }
        )
    }
    editing?.let { team ->
        TeamEditDialog(
            initial = team,
            repo = repo,
            rosterStore = rosterStore,
            onDismiss = { editing = null },
            onDelete = { teamStore.removeTeam(team.id); editing = null; ver++ },
            onSave = { name, slots, blds ->
                teamStore.updateTeam(team.copy(name = name, slots = slots, builds = blds))
                editing = null; ver++
            }
        )
    }
}

@Composable
private fun TeamEditDialog(
    initial: HsrTeam?,
    repo: WikiRepository,
    rosterStore: RosterStore,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (String, List<String?>, List<String?>) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    val slots = remember { mutableStateListOf<String?>().also { l -> l.addAll(initial?.slots ?: listOf(null, null, null, null)) } }
    val builds = remember { mutableStateListOf<String?>().also { l -> l.addAll(initial?.builds ?: listOf(null, null, null, null)) } }
    var pickIdx by remember { mutableStateOf<Int?>(null) }
    var pickBuildIdx by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新建编队" else "编辑编队") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 12) name = it },
                    singleLine = true,
                    placeholder = { Text("编队名称（可留空）", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                for (i in 0..3) {
                    val cid = slots[i]
                    val slotChar = cid?.let { HsrData.character(it) }
                    val nm = slotChar?.name ?: (cid ?: "未选择")
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { pickIdx = i }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${i + 1} 号位", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.width(64.dp))
                        if (slotChar != null) {
                            WikiIcon(
                                path = repo.characterIcon(slotChar.name),
                                width = 26.dp, height = 26.dp,
                                placeholderText = slotChar.name,
                                shape = RoundedCornerShape(7.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(nm, color = if (cid != null) TextPrimary else Dim, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("选择", color = Accent, fontSize = 12.sp)
                    }
                    val cid2 = slots[i]
                    val bs = cid2?.let { rosterStore.get(it)?.builds } ?: emptyList()
                    if (bs.isNotEmpty()) {
                        val curB = builds[i]?.let { bid -> bs.firstOrNull { it.id == bid }?.name } ?: "实际装配"
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { pickBuildIdx = i }.padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("配装", color = Dim, fontSize = 12.sp, modifier = Modifier.width(56.dp).padding(start = 8.dp))
                            Text(curB, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("切换", color = Accent, fontSize = 11.sp)
                        }
                    }
                }
                if (rosterStore.characters.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("角色仓库还没有角色，请先到「角色」里添加。", color = Danger, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), slots.toList(), builds.toList()) }) { Text("保存", color = Accent) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除", color = Danger) }
                }
                TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) }
            }
        }
    )

    pickIdx?.let { idx ->
        val chars = rosterStore.characters.values.sortedBy { HsrData.character(it.id)?.releaseOrder ?: 0 }
        AlertDialog(
            onDismissRequest = { pickIdx = null },
            title = { Text("${idx + 1} 号位") },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth().clickable { slots[idx] = null; pickIdx = null }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { Text("空位（清空）", color = Dim, fontSize = 13.sp) }
                    for (c in chars) {
                        val ch = HsrData.character(c.id) ?: continue
                        val used = slots.indexOfFirst { it == c.id }
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (used >= 0 && used != idx) AppSurfaceHi else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable(enabled = used < 0 || used == idx) { slots[idx] = c.id; pickIdx = null }
                                .padding(vertical = 9.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = repo.characterIcon(ch.name),
                                width = 32.dp, height = 32.dp,
                                placeholderText = ch.name,
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(ch.name, color = if (used >= 0 && used != idx) Dim else TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(
                                if (used >= 0 && used != idx) "已在 ${used + 1} 号位" else "Lv.${c.level}",
                                color = TextSecondary, fontSize = 12.sp
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickIdx = null }) { Text("取消", color = TextSecondary) } }
        )
    }

    pickBuildIdx?.let { idx ->
        val cid = slots[idx]
        val bs = cid?.let { rosterStore.get(it)?.builds } ?: emptyList()
        AlertDialog(
            onDismissRequest = { pickBuildIdx = null },
            title = { Text("${idx + 1} 号位配装") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth().clickable { builds[idx] = null; pickBuildIdx = null }.padding(vertical = 9.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("实际装配（角色页当前配置）", color = if (builds[idx] == null) Accent else TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        if (builds[idx] == null) Text("当前", color = Accent, fontSize = 11.sp)
                    }
                    for (b in bs) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (builds[idx] == b.id) AccentSoft else Color.Transparent)
                                .clickable { builds[idx] = b.id; pickBuildIdx = null }
                                .padding(vertical = 9.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(b.name, color = if (builds[idx] == b.id) Accent else TextPrimary, fontSize = 13.sp)
                                Text("Lv.${b.level} · E${b.eidolon} · 遗器 ${b.relics.size} 件", color = TextSecondary, fontSize = 11.sp)
                            }
                            if (builds[idx] == b.id) Text("当前", color = Accent, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickBuildIdx = null }) { Text("取消", color = TextSecondary) } }
        )
    }
}
