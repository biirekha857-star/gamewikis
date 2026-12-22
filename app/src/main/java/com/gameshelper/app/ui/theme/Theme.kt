package com.gameshelper.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.gameshelper.app.ui.components.LocalPagePadding
import com.gameshelper.app.ui.components.rememberPagePadding
import androidx.compose.ui.unit.dp

/**
 * Editorial Minimal 设计 tokens。
 * 浅色主题 + 玉绿色强调 + 少量深蓝灰重点模块，详见《GameWIKIS Android UI 改版实施规范》。
 */

// ---------- 新 tokens ----------
val Bg = Color(0xFFF7F8F5)          // 页面主背景，微暖灰白
val Surface = Color(0xFFFFFFFF)     // 内容区域、轻量卡片
val SurfaceSoft = Color(0xFFF1F4F0) // 次级图标底、轻分区
val Ink = Color(0xFF202A32)         // 主标题、正文
val InkMuted = Color(0xFF7D898C)    // 说明、辅助信息
val InkFaint = Color(0xFFA0AAA5)    // 次要标签、弱提示
val Line = Color(0xFFE7EBE7)        // 细分隔线、轻边框
val Primary = Color(0xFF17877C)     // 主按钮、选中态、关键图标
val PrimarySoft = Color(0xFFE8F3EF) // 选中背景、分类图标底
val PrimaryLine = Color(0xFFD6E9E1) // 选中胶囊描边
val Navy = Color(0xFF263A49)        // 少量重点功能模块
val NavyMuted = Color(0xFFC1CED0)   // 深色模块内的辅助文字
val Sand = Color(0xFFF3EEE4)        // 可选属性/稀有度辅助底色

// ---------- 兼容旧代码的别名（统一指向新 tokens） ----------
val AppBg = Bg
val AppSurface = Surface
val AppSurfaceHi = SurfaceSoft
val AppBorder = Line
val Accent = Primary
val AccentSoft = PrimarySoft
val AccentInk = Color.White
val TextPrimary = Ink
val TextSecondary = InkMuted
val TextTertiary = InkFaint
val Dim = InkFaint
val Gold = Color(0xFFB7791F)
val Green = Primary
val Danger = Color(0xFFC0392B)

private val LightColors = lightColorScheme(
    primary = Primary,
    onPrimary = Color.White,
    primaryContainer = PrimarySoft,
    onPrimaryContainer = Primary,
    secondary = SurfaceSoft,
    onSecondary = Ink,
    background = Bg,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    surfaceVariant = SurfaceSoft,
    onSurfaceVariant = InkMuted,
    outline = Line,
    outlineVariant = Line,
    error = Danger,
    onError = Color.White
)

private val EditorialShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp)
)

@Composable
fun GamesHelperTheme(content: @Composable () -> Unit) {
    val pagePad = rememberPagePadding()
    MaterialTheme(colorScheme = LightColors, shapes = EditorialShapes) {
        // 统一向所有页面提供响应式左右边距（360dp 窄屏自动收窄为 16dp）
        CompositionLocalProvider(LocalPagePadding provides pagePad, content = content)
    }
}
