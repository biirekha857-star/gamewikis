package com.gameshelper.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.pack.PackAssets
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Dim

private val iconCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

private fun loadIconBitmap(ctx: Context, path: String): Bitmap? {
    if (path.isBlank()) return null
    iconCache.get(path)?.let { return it }
    val bmp = runCatching {
        PackAssets.open(ctx, path)?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull() ?: return null
    iconCache.put(path, bmp)
    return bmp
}

/**
 * 本地 Wiki 图标（资源包 wiki_icons / modules 目录的 webp 文件），带内存 LRU 缓存。
 * 缺失时显示圆角占位块（可放一个单字）。
 */
@Composable
fun WikiIcon(
    path: String,
    modifier: Modifier = Modifier,
    width: Dp = 40.dp,
    height: Dp = 40.dp,
    placeholderText: String = "",
    shape: RoundedCornerShape = RoundedCornerShape(8.dp),
    fit: Boolean = false,
    contentDescription: String? = null
) {
    val ctx = LocalContext.current
    val bmp = remember(path) { if (path.isBlank()) null else loadIconBitmap(ctx, path) }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = if (fit) ContentScale.Fit else ContentScale.Crop,
            modifier = modifier.size(width, height).clip(shape)
        )
    } else {
        Box(
            modifier = modifier.size(width, height).clip(shape).background(AppSurfaceHi),
            contentAlignment = Alignment.Center
        ) {
            Text(
                placeholderText.take(1).ifEmpty { "?" },
                color = Dim,
                fontSize = (minOf(width.value, height.value) * 0.4f).coerceIn(9f, 22f).sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
