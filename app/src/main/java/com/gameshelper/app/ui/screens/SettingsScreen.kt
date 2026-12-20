package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.BuildConfig
import com.gameshelper.app.data.AppSettings
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.InfoRow
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.ToggleRow
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiMeta
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    meta: WikiMeta?,
    overlayRunning: Boolean,
    accessibilityOn: Boolean,
    onToggleOverlay: () -> Unit,
    onBlur: (Boolean) -> Unit,
    onAnimations: (Boolean) -> Unit,
    onPanelOpacity: (Float) -> Unit,
    onToggleAutoDetect: (Boolean) -> Unit,
    onOpenPacks: () -> Unit,
    onOpenAnnouncement: () -> Unit = {},
    onCheckUpdate: () -> Unit = {}
) {
    val tier = when {
        settings.blurEnabled -> "增强档"
        settings.animationsEnabled -> "标准档"
        else -> "省电档"
    }
    val tierDesc = when {
        settings.blurEnabled -> "已开启（悬浮窗面板的磨砂玻璃质感，不影响背景画面）"
        settings.animationsEnabled -> "轻量过渡动画，无毛玻璃"
        else -> "纯色不透明 · 无动画，游戏过程中最省资源"
    }
    val autoDetectActive = settings.autoDetect && accessibilityOn
    val autoDetectDesc = when {
        autoDetectActive -> "已开启：切到已适配的游戏（如崩坏：星穹铁道）时，自动切换到对应数据包"
        accessibilityOn -> "无障碍服务已开启。打开后按前台应用包名自动切换数据包；不读取屏幕内容"
        else -> "默认关闭。开启需授权「无障碍」服务，只读取前台应用包名用于匹配数据包，不读取屏幕内容"
    }
    val uriHandler = LocalUriHandler.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item { ScreenTopBar("设置") }

        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                // ---------- 悬浮窗 ----------
                SettingSection("悬浮窗") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleOverlay)
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("悬浮窗速查", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "在游戏画面上显示速查气泡；首次开启需授权「显示在其他应用上层」",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (overlayRunning) AppSurfaceHi else AccentSoft)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                if (overlayRunning) "关闭" else "开启",
                                color = if (overlayRunning) TextSecondary else Accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Hairline()
                    Column(Modifier.padding(vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("面板透明度", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text("${(settings.panelOpacity * 100).roundToInt()}%", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        Slider(
                            value = settings.panelOpacity,
                            onValueChange = onPanelOpacity,
                            valueRange = 0.5f..1f,
                            steps = 4,
                            modifier = Modifier.fillMaxWidth(),
                            colors = SliderDefaults.colors(
                                thumbColor = Accent,
                                activeTrackColor = Accent,
                                inactiveTrackColor = AppBorder,
                                activeTickColor = Color.Transparent,
                                inactiveTickColor = Color.Transparent
                            )
                        )
                        Text(
                            "只影响悬浮窗面板底色（0.5 更透，1.0 不透明）；毛玻璃质感开启时在此基础上叠加磨砂",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                // ---------- 外观与性能 ----------
                Spacer(Modifier.height(22.dp))
                SettingSection("外观与性能") {
                    ToggleRow(
                        title = "毛玻璃质感",
                        subtitle = "悬浮窗面板变为半透明磨砂玻璃（只作用于悬浮窗本身，不模糊背景画面；默认关闭）",
                        checked = settings.blurEnabled,
                        onCheckedChange = onBlur
                    )
                    Hairline()
                    ToggleRow(
                        title = "过渡动画",
                        subtitle = "页面切换与展开 / 收起的淡入动效（默认关闭）",
                        checked = settings.animationsEnabled,
                        onCheckedChange = onAnimations
                    )
                    Hairline()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("当前档位", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(AccentSoft)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(tier, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(tierDesc, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                    }
                }

                // ---------- 游戏识别 ----------
                Spacer(Modifier.height(22.dp))
                SettingSection("游戏识别") {
                    ToggleRow(
                        title = "自动识别当前游戏",
                        subtitle = autoDetectDesc,
                        checked = autoDetectActive,
                        onCheckedChange = onToggleAutoDetect
                    )
                }

                // ---------- 数据包 ----------
                Spacer(Modifier.height(22.dp))
                SettingSection("数据包") {
                    if (meta != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(meta.gameName, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "数据包 v${meta.packVersion} · schema v${meta.schemaVersion} · 来源 ${meta.source}",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AccentSoft)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("已加载", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        Hairline()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenPacks)
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("管理数据包", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(3.dp))
                            Text("切换游戏、导入 / 导出数据包（单个 .db 文件）", color = TextSecondary, fontSize = 12.sp)
                        }
                        Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
                    }
                }

                // ---------- 关于 ----------
                Spacer(Modifier.height(22.dp))
                SettingSection("关于") {
                    InfoRow("公告", "查看最新公告与更新说明", valueColor = Accent, onClick = onOpenAnnouncement)
                    InfoRow("检查更新", "当前版本 v${BuildConfig.VERSION_NAME}", valueColor = Accent, onClick = onCheckUpdate)
                    InfoRow("作者", "miguan443")
                    InfoRow(
                        "反馈",
                        "miguan443@outlook.com",
                        valueColor = Accent,
                        onClick = { runCatching { uriHandler.openUri("mailto:miguan443@outlook.com") } }
                    )
                    InfoRow("QQ 群", "1076860738（崩坏：星穹铁道交流群）")
                    InfoRow("版本", "v${BuildConfig.VERSION_NAME} · Wiki 数据包版（SQLite）", divider = false)
                    Hairline()
                    Column(Modifier.padding(vertical = 14.dp)) {
                        Text("说明", color = TextSecondary, fontSize = 13.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "本工具仅展示玩家整理的客观信息，不读取、不修改任何游戏数据，也不提供自动操作。数据整理自公开 Wiki，原文、图片与视频版权归原作者所有，详情页提供原页面跳转。",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }

                // ---------- 数据来源与版权 ----------
                Spacer(Modifier.height(22.dp))
                SettingSection("数据来源与版权") {
                    Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SourceLine("配装 / 星魂 / 图标来自米游社 开拓者笔记")
                        SourceLine("基础图鉴来自 BWIKI 崩坏：星穹铁道 WIKI")
                        SourceLine("抽卡分析来源于 HOYOGET-NEXT")
                        SourceLine("排轴及我见奇旅来自绯绯狐工具箱")
                        SourceLine("仅保存结构化文本与图标用于离线速查")
                        SourceLine("原文、图片与版权归原作者及米游社、BWIKI 所有")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            color = TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(AppSurface)
                .border(1.dp, AppBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SourceLine(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 7.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(Accent)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
    }
}
