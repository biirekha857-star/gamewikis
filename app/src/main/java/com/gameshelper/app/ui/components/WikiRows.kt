package com.gameshelper.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiCharacter
import com.gameshelper.app.wiki.WikiEquipment
import com.gameshelper.app.wiki.WikiGuide
import com.gameshelper.app.wiki.WikiMaterial
import com.gameshelper.app.wiki.WikiSet

fun elementColor(element: String): Color = when (element) {
    "物理" -> Color(0xFF64748B)
    "火" -> Color(0xFFDC2626)
    "冰" -> Color(0xFF0284C7)
    "雷" -> Color(0xFF9333EA)
    "风" -> Color(0xFF059669)
    "量子" -> Color(0xFF4F46E5)
    "虚数" -> Color(0xFFD97706)
    else -> Accent
}

fun rarityStars(rarity: Int): String = "★".repeat(rarity.coerceIn(0, 5))

@Composable
fun CharacterRow(ch: WikiCharacter, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = ch.icon,
                width = 42.dp,
                height = 42.dp,
                placeholderText = ch.name,
                shape = RoundedCornerShape(10.dp),
                contentDescription = ch.name
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Text(rarityStars(ch.rarity), color = Gold, fontSize = 10.sp)
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(elementColor(ch.element), size = 6)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        listOf(ch.path, ch.element).filter { it.isNotEmpty() }.joinToString(" · "),
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}

@Composable
fun EquipmentRow(eq: WikiEquipment, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = eq.icon,
                width = 36.dp,
                height = 48.dp,
                placeholderText = eq.name,
                shape = RoundedCornerShape(6.dp),
                fit = true,
                contentDescription = eq.name
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(eq.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Text(rarityStars(eq.rarity), color = Gold, fontSize = 10.sp)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    listOf(eq.path, eq.skillName.ifEmpty { "" }).filter { it.isNotEmpty() }.joinToString(" · "),
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}

@Composable
fun SetRow(set: WikiSet, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = set.icon,
                width = 36.dp,
                height = 36.dp,
                placeholderText = set.name,
                shape = RoundedCornerShape(8.dp),
                fit = true,
                contentDescription = set.name
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(set.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Text(set.category, color = TextSecondary, fontSize = 11.sp)
                }
                Spacer(Modifier.height(2.dp))
                val preview = set.twoPiece.ifEmpty { set.fourPiece }.replace("\n", " ")
                Text(
                    if (preview.isEmpty()) "套装效果见详情" else "2件套：$preview",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}

@Composable
fun MaterialRow(m: WikiMaterial, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = m.icon,
                width = 34.dp,
                height = 34.dp,
                placeholderText = m.name,
                shape = RoundedCornerShape(8.dp),
                fit = true,
                contentDescription = m.name
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Text(rarityStars(m.rarity), color = Gold, fontSize = 10.sp)
                }
                Spacer(Modifier.height(2.dp))
                Text(m.matType.ifEmpty { "材料" }, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}

@Composable
fun GuideRow(guide: WikiGuide, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(guide.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    listOf(guide.source, guide.category).filter { it.isNotEmpty() }.joinToString(" · "),
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            Icon(AppIcons.Open, contentDescription = "打开链接", tint = Dim, modifier = Modifier.size(18.dp))
        }
        if (showDivider) Hairline()
    }
}
