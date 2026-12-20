package com.gameshelper.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.pack.RemotePack
import com.gameshelper.app.ui.PackCenterState
import com.gameshelper.app.ui.PackDownloadState
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary

/**
 * 空壳首次启动页：检测手机里已安装的游戏 → 从 Gitee / GitHub 下载对应资源包 → 自动导入。
 * 应用本体不携带任何游戏数据；资源包安装完成后由 AppRoot 自动切换到主界面。
 */
@Composable
fun PackSetupScreen(
    state: PackCenterState,
    onRetry: () -> Unit,
    onDownload: (RemotePack) -> Unit,
    onImportUri: (Uri) -> Unit,
) {
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onImportUri(uri)
    }
    val catalog = state.catalog

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(AppBg),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 64.dp, bottom = 32.dp)
    ) {
        item {
            Text("GameWIKIS", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("首次使用 · 安装资源包", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Text(
                "应用本体不内置游戏数据。启动时会检测手机里已安装的游戏，从 Gitee（国内镜像）/ GitHub 下载对应的资源包并自动导入。",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(22.dp))
        }

        if (catalog == null) {
            if (state.loadingCatalog || state.catalogError == null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("正在获取资源包列表…", color = TextSecondary, fontSize = 14.sp)
                    }
                }
            } else {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppSurfaceHi)
                            .padding(16.dp)
                    ) {
                        Text(state.catalogError, color = Danger, fontSize = 13.sp, lineHeight = 20.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onRetry,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
                        ) {
                            Text("重试", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        } else {
            val deviceNames = catalog.packs
                .filter { it.gameId in state.deviceGameIds }
                .map { it.gameName.ifBlank { it.gameId } }
            val anyDownloading = state.downloads.values.any { it.active }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppSurfaceHi)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (deviceNames.isNotEmpty()) {
                        Text(
                            "已检测到本机游戏：${deviceNames.joinToString("、")}",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (anyDownloading) "正在自动下载对应的资源包，请保持网络畅通…" else "匹配的资源包会自动下载并导入；也可以从下方手动选择。",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    } else {
                        Text("未检测到已安装的游戏", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "请从下方手动选择要下载的资源包；安装完游戏后也可以回来重新检测。",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    if (state.loadingCatalog) {
                        Spacer(Modifier.height(8.dp))
                        Text("正在刷新资源包列表…", color = Dim, fontSize = 11.sp)
                    }
                    if (state.catalogError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(state.catalogError, color = Danger, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            items(catalog.packs, key = { it.gameId }) { pack ->
                PackSetupCard(
                    pack = pack,
                    detected = pack.gameId in state.deviceGameIds,
                    download = state.downloads[pack.gameId],
                    error = state.errors[pack.gameId],
                    onDownload = { onDownload(pack) }
                )
                Spacer(Modifier.height(10.dp))
            }

            item {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onRetry, enabled = !state.loadingCatalog) {
                        Text("重新检测", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                        Text("手动导入数据包", color = TextSecondary, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "资源包托管在 Gitee 与 GitHub Releases（互为镜像），单个包约几十 MB；下载完成后会校验并自动导入到应用。",
                    color = Dim,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        if (catalog == null) {
            item {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                    Text("手动导入数据包（.db）", color = TextSecondary, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun PackSetupCard(
    pack: RemotePack,
    detected: Boolean,
    download: PackDownloadState?,
    error: String?,
    onDownload: () -> Unit
) {
    val active = download?.active == true
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pack.gameName.ifBlank { pack.gameId },
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (detected) {
                Text(
                    "已检测到",
                    color = Accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AccentSoft)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        val metaParts = ArrayList<String>()
        if (pack.packVersion.isNotBlank()) metaParts += "v${pack.packVersion}"
        if (pack.sizeMb.isNotBlank()) metaParts += pack.sizeMb
        if (pack.updatedAt.isNotBlank()) metaParts += "更新于 ${pack.updatedAt.take(10)}"
        if (metaParts.isNotEmpty()) {
            Text(metaParts.joinToString(" · "), color = TextSecondary, fontSize = 12.sp)
        }

        if (active) {
            Spacer(Modifier.height(12.dp))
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
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    download?.installing == true -> "校验并导入中…"
                    progress != null && progress > 0f -> "下载中 ${(progress * 100).toInt()}%"
                    else -> "正在连接资源包服务…"
                },
                color = TextSecondary,
                fontSize = 12.sp
            )
        } else {
            if (!error.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("下载失败：$error", color = Danger, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = if (!error.isNullOrBlank()) "重试下载" else "下载资源包"
                Button(
                    onClick = onDownload,
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (detected) Accent else AppSurfaceHi,
                        contentColor = if (detected) Color.White else TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
