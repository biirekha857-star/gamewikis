package com.gameshelper.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary

/**
 * 页面左右安全边距（360dp 窄屏 16dp / 常规 20dp / 平板 24dp），
 * 由 GamesHelperTheme 提供，页面统一读取以适配 360 / 393 / 412dp。
 */
val LocalPagePadding = compositionLocalOf { 20.dp }

/** 根据当前屏幕宽度选择页面左右边距。 */
@Composable
fun rememberPagePadding(): Dp {
    val w = LocalConfiguration.current.screenWidthDp
    return when {
        w < 380 -> 16.dp
        w >= 600 -> 24.dp
        else -> 20.dp
    }
}

/** 当前页面的左右安全边距。 */
@Composable
fun pagePadding(): Dp = LocalPagePadding.current

/** Modifier：给页面加左右安全边距。 */
@Composable
fun Modifier.pagePadding(): Modifier = this.padding(horizontal = LocalPagePadding.current)

/** 统一的空 / 错误状态卡片。 */
@Composable
fun EmptyStateCard(
    title: String,
    hint: String = "",
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppSurface)
            .border(1.dp, AppBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (hint.isNotBlank()) {
            Text(hint, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        }
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Accent.copy(alpha = 0.10f))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(actionText, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** 统一的区块小标题：左侧标题 + 可选右侧说明/操作。 */
@Composable
fun BlockHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

/** 轻量提示条（说明、警示、成功）。 */
@Composable
fun NoteBanner(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TextSecondary,
    background: Color = com.gameshelper.app.ui.theme.SurfaceSoft
) {
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(horizontal = 13.dp, vertical = 10.dp)
    )
}
