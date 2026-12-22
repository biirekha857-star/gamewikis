package com.gameshelper.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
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
import com.gameshelper.app.pack.RemotePack
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.PackCenterState
import com.gameshelper.app.ui.PackDownloadState
import com.gameshelper.app.ui.components.AlertDialog
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.PageHeading
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.components.SectionTitle
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiPackEntry

@Composable
fun PacksScreen(
    packs: List<WikiPackEntry>,
    currentId: String,
    center: PackCenterState,
    onSelect: (String) -> Unit,
    onDownload: (RemotePack) -> Unit,
    onRefreshCatalog: () -> Unit,
    onRemove: (String) -> Unit,
    onImportUri: (Uri) -> Unit,
    onExportUri: (Uri) -> Unit,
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
    val catalog = center.catalog

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item { ScreenTopBar("数据包", onBack = onBack) }

        item {
            Column(Modifier.pagePadding()) {
                PageHeading("DATA PACKS", "数据包", "游戏数据独立更新，无需重装应用。")
                Spacer(Modifier.height(6.dp))
                SectionTitle("已安装 · ${packs.size} 个")
                Spacer(Modifier.height(4.dp))
            }
        }
        if (packs.isEmpty()) {
            item {
                Text(
                    "还没有安装资源包。请在下方下载在线资源包，或手动导入 .db 数据包。",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.pagePadding().padding(vertical = 10.dp)
                )
            }
        }
        items(packs, key = { "local_${it.meta.gameId}" }) { entry ->
            PackRow(
                entry = entry,
                isCurrent = entry.meta.gameId == currentId,
                showDivider = entry != packs.lastOrNull(),
                onSelect = { onSelect(entry.meta.gameId) },
                onDelete = { pendingDelete = entry }
            )
        }

        item {
            Column(Modifier.pagePadding()) {
                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("在线资源包", Modifier.weight(1f))
                    if (center.loadingCatalog) {
                        CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        "刷新 / 重新检测",
                        color = Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = !center.loadingCatalog, onClick = onRefreshCatalog)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                val detectedNames = catalog?.packs
                    ?.filter { it.gameId in center.deviceGameIds }
                    ?.map { it.gameName.ifBlank { it.gameId } }
                    .orEmpty()
                Text(
                    if (detectedNames.isNotEmpty()) "本机已检测到：${detectedNames.joinToString("、")}"
                    else if (catalog != null) "未检测到本机已安装的游戏，可按需手动下载"
                    else "检测手机里已安装的游戏并匹配资源包",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                if (!center.catalogError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(center.catalogError, color = Danger, fontSize = 12.sp, lineHeight = 17.sp)
                }
                Spacer(Modifier.height(8.dp))
                if (catalog == null) {
                    if (center.loadingCatalog) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("正在获取资源包列表…", color = TextSecondary, fontSize = 13.sp)
                        }
                    } else if (!center.catalogError.isNullOrBlank()) {
                        TextButton(onClick = onRefreshCatalog, contentPadding = PaddingValues(0.dp)) {
                            Text("重试", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        if (catalog != null) {
            items(catalog.packs, key = { "remote_${it.gameId}" }) { pack ->
                val local = packs.firstOrNull { it.meta.gameId == pack.gameId }
                PackRemoteRow(
                    pack = pack,
                    detected = pack.gameId in center.deviceGameIds,
                    localVersion = local?.meta?.packVersion,
                    download = center.downloads[pack.gameId],
                    error = center.errors[pack.gameId],
                    onDownload = { onDownload(pack) },
                    showDivider = pack != catalog.packs.lastOrNull()
                )
            }
        }

        item {
            Column(Modifier.pagePadding()) {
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
                    "应用本体不内置游戏数据；资源包从 Gitee / GitHub Releases（互为镜像）下载，校验大小与 sha256 后自动解压并导入。" +
                        "手动导入的 .db 仅含图鉴文本数据，不含图标与计算数据；完整功能请下载在线资源包。",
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
            title = { Text("移除资源包？", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "将删除「${target.meta.gameName}」的数据包和本机资源文件；若还有其他已安装的数据包会自动切换。",
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = target.meta.gameId
                    pendingDelete = null
                    onRemove(id)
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
                .pagePadding().padding(vertical = 12.dp),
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
                    "本机资源包 · v${m.packVersion} · schema v${m.schemaVersion} · 整理于 ${m.builtAt.take(10)}",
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
        if (showDivider) Box(Modifier.pagePadding()) { Hairline() }
    }
}

@Composable
private fun PackRemoteRow(
    pack: RemotePack,
    detected: Boolean,
    localVersion: String?,
    download: PackDownloadState?,
    error: String?,
    onDownload: () -> Unit,
    showDivider: Boolean
) {
    val active = download?.active == true
    Column(Modifier.fillMaxWidth().pagePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(pack.gameName.ifBlank { pack.gameId }, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    if (detected) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "本机已安装",
                            color = Accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(AccentSoft)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                val parts = ArrayList<String>()
                if (pack.packVersion.isNotBlank()) parts += "v${pack.packVersion}"
                if (pack.sizeMb.isNotBlank()) parts += pack.sizeMb
                if (pack.updatedAt.isNotBlank()) parts += "更新于 ${pack.updatedAt.take(10)}"
                Text(parts.joinToString(" · "), color = TextSecondary, fontSize = 12.sp)
                when {
                    active -> {
                        Spacer(Modifier.height(8.dp))
                        val progress = download?.progress
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(AppBorder)
                        ) {
                            val fraction = when {
                                download?.installing == true -> 1f
                                progress != null -> progress.coerceIn(0f, 1f)
                                else -> 0.08f
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth(fraction)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Accent)
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            when {
                                download?.installing == true -> "校验并导入中…"
                                progress != null && progress > 0f -> "下载中 ${(progress * 100).toInt()}%"
                                else -> "正在连接资源包服务…"
                            },
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    !error.isNullOrBlank() -> {
                        Spacer(Modifier.height(4.dp))
                        Text("下载失败：$error", color = Danger, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    else -> {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                localVersion == null -> "未安装"
                                localVersion == pack.packVersion -> "已安装最新版本"
                                else -> "本机 v$localVersion，可更新"
                            },
                            color = if (localVersion != null && localVersion == pack.packVersion) Accent else TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            if (!active) {
                val installedLatest = localVersion != null && localVersion == pack.packVersion
                if (!installedLatest) {
                    val label = when {
                        localVersion == null -> "下载"
                        !error.isNullOrBlank() -> "重试"
                        else -> "更新"
                    }
                    Text(
                        label,
                        color = Accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AccentSoft)
                            .clickable(onClick = onDownload)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                } else {
                    Icon(AppIcons.Check, contentDescription = "已安装", tint = Accent, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (showDivider) Hairline()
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
