package com.gameshelper.app.ui.screens

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as GColor
import android.graphics.Paint
import android.os.Build
import android.os.Environment
import android.provider.MediaStore

/**
 * 生成行动轴分享卡（PNG 图片）并写入相册 Pictures/工具箱。
 * 返回相册地址；Android 10 以下或无权限时返回 null。
 */
fun saveAxisShareCard(ctx: Context, title: String, subtitle: String, lines: List<String>): String? {
    if (Build.VERSION.SDK_INT < 29) return null
    val w = 760
    val pad = 30
    val lineH = 36
    val bodyTop = pad + 112
    val h = bodyTop + lines.size * lineH + 64
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    cv.drawColor(GColor.parseColor("#11151C"))
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    p.color = GColor.parseColor("#E8B84B"); p.textSize = 36f; p.isFakeBoldText = true
    cv.drawText(title.take(22), pad.toFloat(), (pad + 36).toFloat(), p)
    p.color = GColor.parseColor("#9AA3B2"); p.textSize = 21f; p.isFakeBoldText = false
    cv.drawText(subtitle.take(40), pad.toFloat(), (pad + 70).toFloat(), p)
    // 分隔线
    p.color = GColor.parseColor("#2A303C"); p.strokeWidth = 1.5f
    cv.drawLine(pad.toFloat(), (pad + 86).toFloat(), (w - pad).toFloat(), (pad + 86).toFloat(), p)

    p.textSize = 22f
    var y = bodyTop.toFloat() + 18f
    for (ln in lines) {
        p.color = when {
            ln.contains("阿哈时刻") -> GColor.parseColor("#9D7CF5")
            ln.contains("终结技") -> GColor.parseColor("#E8B84B")
            ln.contains("敌方行动") -> GColor.parseColor("#E06C6C")
            else -> GColor.parseColor("#D6DAE2")
        }
        cv.drawText(ln.take(52), pad.toFloat(), y, p)
        y += lineH
    }
    p.color = GColor.parseColor("#5B6472"); p.textSize = 17f
    cv.drawText("长夜月小助手 · 工具箱 · 行动轴分享卡", pad.toFloat(), (h - 22).toFloat(), p)

    val name = "axis_card_${System.currentTimeMillis()}.png"
    return runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/工具箱")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        ctx.contentResolver.update(uri, values, null, null)
        "相册/Pictures/工具箱/$name"
    }.getOrNull()
}
