package com.gameshelper.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary

/**
 * 轻量 Markdown 渲染：支持 # / ## / ### 标题、- / * 列表、> 引用、--- 分隔线和 **加粗**。
 * 足够渲染公告与更新日志，不引入第三方 Markdown 库。
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val lines = markdown.removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .lines()
    Column(modifier) {
        for (raw in lines) {
            val line = raw.trimEnd()
            val trimmed = line.trimStart()
            when {
                trimmed.isEmpty() -> Spacer(Modifier.height(6.dp))
                trimmed == "---" || trimmed == "***" -> {
                    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(AppBorder))
                }
                trimmed.startsWith("### ") -> {
                    Text(
                        inlineMarkdown(trimmed.removePrefix("### ")),
                        color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                trimmed.startsWith("## ") -> {
                    Text(
                        inlineMarkdown(trimmed.removePrefix("## ")),
                        color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp, bottom = 3.dp)
                    )
                }
                trimmed.startsWith("# ") -> {
                    Text(
                        inlineMarkdown(trimmed.removePrefix("# ")),
                        color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        lineHeight = 24.sp, modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                trimmed.startsWith("> ") -> {
                    Row(
                        Modifier
                            .padding(vertical = 2.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            .background(AppSurfaceHi)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            inlineMarkdown(trimmed.removePrefix("> ")),
                            color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp
                        )
                    }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val text = inlineMarkdown(trimmed.substring(2))
                    val indent = line.length - trimmed.length
                    Row(
                        Modifier.padding(start = (indent * 3).dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            Modifier
                                .padding(top = 7.dp)
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(Accent)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(text, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
                else -> {
                    val numbered = Regex("^\\d+\\.\\s+").find(trimmed)
                    if (numbered != null) {
                        val marker = trimmed.substring(0, numbered.range.last + 1)
                        val text = inlineMarkdown(trimmed.substring(numbered.range.last + 1))
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            Text(marker, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                            Spacer(Modifier.width(4.dp))
                            Text(text, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    } else {
                        Text(
                            inlineMarkdown(trimmed),
                            color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    var bold = false
    val buf = StringBuilder()
    fun flush() {
        if (buf.isEmpty()) return
        val chunk = buf.toString()
        if (bold) {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(chunk) }
        } else {
            append(chunk)
        }
        buf.clear()
    }
    while (i < text.length) {
        if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
            flush()
            bold = !bold
            i += 2
        } else {
            buf.append(text[i])
            i++
        }
    }
    flush()
}
