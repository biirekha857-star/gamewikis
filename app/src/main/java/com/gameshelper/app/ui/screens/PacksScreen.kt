package com.gameshelper.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.gameshelper.app.ui.components.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.SectionTitle
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiPackEntry

@Composable
fun PacksScreen(
    packs: List<WikiPackEntry>,
    currentId: String,
    onSelect: (String) -> Unit,
    onImportUri: (Uri) -> Unit,
    onExportUri: (Uri) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<WikiPackEntry?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onImportUri(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) onExportUri(uri)
    }
    val current = packs.firstOrNull { it.meta.gameId == currentId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item { ScreenTopBar("数据包", onBack = onBack) }

        item {
            SectionTitle(
                "已安装 · ${packs.size} 个",
                Modifier.padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 4.dp)
            )
        }
        items(packs, key = { it.meta.gameId }) { entry ->
            PackRow(
                entry = entry,
                isCurrent = entry.meta.gameId == currentId,
                showDivider = entry != packs.lastOrNull(),
                onSelect = { onSelect(entry.meta.gameId) },
                onDelete = { pendingDelete = entry }
            )
        }

        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(24.dp))
                SectionTitle("导入 / 导出")
                Spacer(Modifier.height(2.dp))
                ActionRow(
                    title = "导入数据包",
                    subtitle = "选择单个 .db 数据包文件（SQLite），校验通过后保存到本机并切换过去",
                    showDivider = true,
                    onClick = { importLauncher.launch(arrayOf("*/*")) }
                )
                if (current != null) {
                    ActionRow(
                        title = "导出当前数据包",
                        subtitle = "把「${current.meta.gameName}」导出为 .db 文件，方便分享给其他玩家",
                        showDivider = false,
                        onClick = {
                            exportLauncher.launch("gameshelper_${current.meta.gameId}_v${current.meta.packVersion}.db")
                        }
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "数据包格式：单个 SQLite 文件（*.db），meta 表内 schema_version = 1，含 characters / equipment / sets / materials / guides / search_index。" +
                        "同 game_id 的导入包会覆盖内置包；移除导入包后恢复内置版本。",
                    color = Dim,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = AppSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("移除导入的数据包？", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "将删除「${target.meta.gameName}」的导入版本；若存在同名内置包会恢复为内置版本。",
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = target.meta.gameId
                    pendingDelete = null
                    onDelete(id)
                }) {
                    Text("移除", color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PackRow(
    entry: WikiPackEntry,
    isCurrent: Boolean,
    showDivider: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val m = entry.meta
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.gameName, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    if (isCurrent) {
                        Spacer(Modifier.width(6.dp))
                        Text("使用中", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${if (entry.imported) "已导入" else "内置"} · 数据包 v${m.packVersion} · schema v${m.schemaVersion} · 整理于 ${m.builtAt.take(10)}",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${m.unitLabel} ${m.countCharacters} · ${m.equipLabel} ${m.countEquipment} · ${m.setLabel} ${m.countSets} · 材料 ${m.countMaterials} · 攻略 ${m.countGuides}" +
                        when {
                            m.countLoadouts > 0 -> " · 配装推荐 ${m.countLoadouts}"
                            m.countBuildChars > 0 -> " · 配装推荐 ${m.countBuildChars}"
                            else -> ""
                        },
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            when {
                isCurrent -> Icon(AppIcons.Check, contentDescription = "当前", tint = Accent, modifier = Modifier.size(18.dp))
                else -> Text("切换", color = TextSecondary, fontSize = 12.sp)
            }
            if (entry.imported) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "移除",
                    color = Danger,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onDelete)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
        }
        if (showDivider) Box(Modifier.padding(horizontal = 20.dp)) { Hairline() }
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}
