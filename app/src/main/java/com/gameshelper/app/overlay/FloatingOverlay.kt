package com.gameshelper.app.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.StatusDot
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.components.elementColor
import com.gameshelper.app.ui.components.rarityStars
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.SearchHit
import com.gameshelper.app.wiki.StatsMath
import com.gameshelper.app.wiki.WikiBuild
import com.gameshelper.app.wiki.WikiCharacter
import com.gameshelper.app.wiki.WikiEidolon
import com.gameshelper.app.wiki.WikiEquipment
import com.gameshelper.app.wiki.WikiGuide
import com.gameshelper.app.wiki.WikiLoadout
import com.gameshelper.app.wiki.mergeLightCones
import com.gameshelper.app.wiki.WikiMaterial
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiRepository
import com.gameshelper.app.wiki.WikiSet
import com.gameshelper.app.hsr.HsrCommunityData
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.HsrPanel
import com.gameshelper.app.hsr.HsrStats
import com.gameshelper.app.hsr.PanelResult
import com.gameshelper.app.hsr.RosterCharacter
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.wiki.WikiTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

private enum class OverlayMode { Bubble, Picker, Quick, List, Detail }

private enum class OverlayCategory { CHARACTERS, EQUIPMENT, SETS, MATERIALS, GUIDES, TOOLS }

private fun OverlayCategory.label(meta: WikiMeta): String = when (this) {
    OverlayCategory.CHARACTERS -> meta.unitLabel
    OverlayCategory.EQUIPMENT -> meta.equipLabel
    OverlayCategory.SETS -> meta.setLabel
    OverlayCategory.MATERIALS -> "材料"
    OverlayCategory.GUIDES -> "攻略"
    OverlayCategory.TOOLS -> "工具"
}

private sealed interface OverlayTarget {
    data class Char(val id: String) : OverlayTarget
    data class Equip(val id: String) : OverlayTarget
    data class Set(val id: String) : OverlayTarget
    data class Mat(val id: String) : OverlayTarget
    data class Guide(val id: String) : OverlayTarget
}

private val PanelWidth = 296.dp
private val Ink = TextPrimary
private val Sub = TextSecondary
private val LocalPanelOpacity = compositionLocalOf { 1f }

/** 面板整体高度上限（相对屏幕）。窗口是 WRAP_CONTENT，不限高时内容一多面板会超出屏幕且无法滚动。 */
@Composable
private fun panelMaxHeight(): Dp =
    (LocalConfiguration.current.screenHeightDp * 0.62f).coerceIn(260f, 560f).dp

private fun rarityWord(rarity: Int): String = if (rarity > 0) "$rarity 星" else "—"

private fun kindLabel(type: String, meta: WikiMeta): String = when (type) {
    WikiTypes.CHARACTER -> meta.unitLabel
    WikiTypes.EQUIPMENT -> meta.equipLabel
    WikiTypes.SET -> meta.setLabel
    WikiTypes.MATERIAL -> "材料"
    else -> "攻略"
}

private fun targetOf(hit: SearchHit): OverlayTarget? = when (hit.entityType) {
    WikiTypes.CHARACTER -> OverlayTarget.Char(hit.entityId)
    WikiTypes.EQUIPMENT -> OverlayTarget.Equip(hit.entityId)
    WikiTypes.SET -> OverlayTarget.Set(hit.entityId)
    WikiTypes.MATERIAL -> OverlayTarget.Mat(hit.entityId)
    WikiTypes.GUIDE -> OverlayTarget.Guide(hit.entityId)
    else -> null
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun FloatingOverlay(
    controller: OverlayController,
    repo: WikiRepository,
    meta: WikiMeta,
    games: List<WikiMeta>,
    blurEnabled: Boolean,
    animationsEnabled: Boolean,
    panelOpacity: Float,
    onSelectGame: (String) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(OverlayMode.Bubble) }
    var category by remember { mutableStateOf(OverlayCategory.CHARACTERS) }
    var query by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<OverlayTarget?>(null) }
    var detailFromList by remember { mutableStateOf(false) }

    SideEffect { controller.setExpanded(mode != OverlayMode.Bubble) }

    // 悬浮窗跳转到应用内页面（如播放视频）时，自动把面板收成悬浮球
    val collapseSeq = OverlayNav.collapseSeq
    LaunchedEffect(collapseSeq) {
        if (collapseSeq > 0) {
            query = ""
            mode = OverlayMode.Bubble
        }
    }

    val focusManager = LocalFocusManager.current
    LaunchedEffect(mode) {
        if (mode != OverlayMode.Quick) {
            focusManager.clearFocus(force = true)
            controller.hideKeyboard()
        }
    }

    val backHandler: () -> Boolean = {
        when {
            mode == OverlayMode.Detail -> {
                target = null
                mode = if (detailFromList) OverlayMode.List else OverlayMode.Quick
                true
            }
            mode == OverlayMode.List -> {
                mode = OverlayMode.Quick
                true
            }
            mode == OverlayMode.Picker -> {
                mode = OverlayMode.Bubble
                true
            }
            mode == OverlayMode.Quick -> {
                query = ""
                mode = OverlayMode.Bubble
                true
            }
            else -> false
        }
    }
    SideEffect { controller.backHandler = backHandler }
    SideEffect {
        controller.bubbleInteractionEnabled = mode == OverlayMode.Bubble
        controller.onBubbleTap = {
            query = ""
            mode = OverlayMode.Quick
        }
        controller.onBubbleLongPress = { mode = OverlayMode.Picker }
    }

    val render: @Composable (OverlayMode) -> Unit = { m ->
        when (m) {
            OverlayMode.Bubble -> BubbleContent(frosted = blurEnabled)
            OverlayMode.Picker -> PickerPanel(
                games = games,
                currentId = meta.gameId,
                blurEnabled = blurEnabled,
                onSelect = { id ->
                    if (id == meta.gameId) mode = OverlayMode.Quick else onSelectGame(id)
                },
                onClose = { mode = OverlayMode.Bubble }
            )
            OverlayMode.Quick -> QuickPanel(
                repo = repo,
                meta = meta,
                query = query,
                onQueryChange = { query = it },
                onCategory = {
                    category = it
                    mode = OverlayMode.List
                },
                onOpenHit = { hit ->
                    targetOf(hit)?.let {
                        target = it
                        detailFromList = false
                        mode = OverlayMode.Detail
                    }
                },
                onCollapse = {
                    query = ""
                    mode = OverlayMode.Bubble
                },
                blurEnabled = blurEnabled
            )
            OverlayMode.List -> ListPanel(
                repo = repo,
                meta = meta,
                category = category,
                blurEnabled = blurEnabled,
                onBack = { mode = OverlayMode.Quick },
                onClose = {
                    query = ""
                    mode = OverlayMode.Bubble
                },
                onOpen = {
                    target = it
                    detailFromList = true
                    mode = OverlayMode.Detail
                }
            )
            OverlayMode.Detail -> DetailPanel(
                repo = repo,
                meta = meta,
                target = target,
                blurEnabled = blurEnabled,
                onBack = {
                    target = null
                    mode = if (detailFromList) OverlayMode.List else OverlayMode.Quick
                },
                onClose = {
                    target = null
                    query = ""
                    mode = OverlayMode.Bubble
                }
            )
        }
    }

    CompositionLocalProvider(LocalPanelOpacity provides panelOpacity) {
        Box(Modifier.onSizeChanged { controller.onContentSizeChanged(it.width, it.height) }) {
            if (animationsEnabled) {
                Crossfade(targetState = mode, animationSpec = tween(150), label = "overlayMode") { m ->
                    render(m)
                }
            } else {
                render(mode)
            }
        }
    }
}

// ---------- 气泡 ----------

@Composable
private fun BubbleContent(frosted: Boolean) {
    Surface(
        modifier = Modifier.size(48.dp),
        shape = CircleShape,
        color = if (frosted) Color(0xE2FFFFFF) else Color.White,
        border = BorderStroke(1.dp, if (frosted) Color(0x66FFFFFF) else Color(0x1F000000)),
        shadowElevation = 6.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(AppIcons.Chest, contentDescription = "打开速查", tint = Accent, modifier = Modifier.size(22.dp))
        }
    }
}

// ---------- 面板基础（毛玻璃质感＝面板自身半透明磨砂，不动背景） ----------

@Composable
private fun rememberFrostBrush(): Brush {
    return remember {
        val size = 96
        val random = java.util.Random(20261218L)
        val pixels = IntArray(size * size)
        for (i in pixels.indices) {
            pixels[i] = if (random.nextBoolean()) {
                (random.nextInt(26) shl 24) or 0xFFFFFF
            } else {
                (random.nextInt(12) shl 24)
            }
        }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
        ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
}

@Composable
private fun PanelSurface(blurEnabled: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val opacity = LocalPanelOpacity.current.coerceIn(0.4f, 1f)
    val maxH = panelMaxHeight()
    if (blurEnabled) {
        val frost = rememberFrostBrush()
        val top = Color(1f, 1f, 1f, 0.949f * opacity)
        val bottom = Color(1f, 1f, 1f, 0.871f * opacity)
        Surface(
            modifier = Modifier.width(PanelWidth).heightIn(max = maxH),
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, Color(0x1F000000)),
            shadowElevation = 8.dp
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(top, bottom)))
                    .drawBehind { drawRect(brush = frost) }
            ) {
                Column(content = content)
            }
        }
    } else {
        Surface(
            modifier = Modifier.width(PanelWidth).heightIn(max = maxH),
            shape = shape,
            color = Color(1f, 1f, 1f, opacity),
            border = BorderStroke(1.dp, Color(0x14000000)),
            shadowElevation = 8.dp
        ) {
            Column(content = content)
        }
    }
}

/** 子页面可滚动内容的高度上限：整体面板上限减去标题栏与返回行。 */
@Composable
private fun subPanelMaxHeight(): Dp = panelMaxHeight() - 88.dp

/** 子工具滚动容器：高度受面板上限约束，内部 verticalScroll，保证底部内容不会被挤出屏幕。 */
@Composable
private fun SubScrollBox(maxHeight: Dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight.coerceAtLeast(120.dp))
            .verticalScroll(rememberScrollState()),
        content = content
    )
}

@Composable
private fun PanelHeader(
    title: String,
    onCollapse: () -> Unit,
    onBack: (() -> Unit)? = null,
    trailing: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Back, contentDescription = "返回", tint = Ink, modifier = Modifier.size(18.dp))
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            color = Ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Text(trailing, color = Sub, fontSize = 12.sp)
            Spacer(Modifier.width(6.dp))
        }
        Box(
            Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onCollapse),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppIcons.Close, contentDescription = "收起悬浮窗", tint = Sub, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun OverlaySearchField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFF5F6F7))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(AppIcons.Search, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, color = Dim, fontSize = 13.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 13.sp),
                cursorBrush = SolidColor(Accent),
                modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier.size(22.dp).clip(CircleShape).clickable { onValueChange("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Close, contentDescription = "清空", tint = Dim, modifier = Modifier.size(14.dp))
            }
        }
    }
}

// ---------- 选游戏 ----------

@Composable
private fun PickerPanel(
    games: List<WikiMeta>,
    currentId: String,
    blurEnabled: Boolean,
    onSelect: (String) -> Unit,
    onClose: () -> Unit
) {
    PanelSurface(blurEnabled) {
        PanelHeader(title = "选择游戏", onCollapse = onClose)
        Column(Modifier.fillMaxWidth().heightIn(max = subPanelMaxHeight()).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
            games.forEach { g ->
                val selected = g.gameId == currentId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(g.gameId) }
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        AppIcons.Chest,
                        contentDescription = null,
                        tint = if (selected) Accent else Ink,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.gameName, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "数据包 v${g.packVersion} · ${g.unitLabel} ${g.countCharacters} · ${g.equipLabel} ${g.countEquipment}",
                            color = Sub,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (selected) {
                        Icon(AppIcons.Check, contentDescription = "当前", tint = Accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "在 App 的「数据包」页可导入更多游戏",
                color = Dim,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

// ---------- 速查（分类 / 搜索） ----------

@Composable
private fun QuickPanel(
    repo: WikiRepository,
    meta: WikiMeta,
    query: String,
    onQueryChange: (String) -> Unit,
    onCategory: (OverlayCategory) -> Unit,
    onOpenHit: (SearchHit) -> Unit,
    onCollapse: () -> Unit,
    blurEnabled: Boolean
) {
    val q = query.trim()
    val hits = remember(repo, q) { if (q.isEmpty()) emptyList() else repo.search(q, 40) }
    // 条目 id → 图标路径（与图鉴列表同一套图标）
    val iconMap = remember(repo) {
        buildMap {
            runCatching { repo.listCharacters() }.getOrDefault(emptyList()).forEach { put("${com.gameshelper.app.wiki.WikiTypes.CHARACTER}:${it.id}", it.icon) }
            runCatching { repo.listEquipment() }.getOrDefault(emptyList()).forEach { put("${com.gameshelper.app.wiki.WikiTypes.EQUIPMENT}:${it.id}", it.icon) }
            runCatching { repo.listSets() }.getOrDefault(emptyList()).forEach { put("${com.gameshelper.app.wiki.WikiTypes.SET}:${it.id}", it.icon) }
            runCatching { repo.listMaterials() }.getOrDefault(emptyList()).forEach { put("${com.gameshelper.app.wiki.WikiTypes.MATERIAL}:${it.id}", it.icon) }
        }
    }

    PanelSurface(blurEnabled) {
        PanelHeader(title = meta.gameName, onCollapse = onCollapse)
        Column(Modifier.fillMaxWidth().heightIn(max = subPanelMaxHeight()).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
            OverlaySearchField(query, onQueryChange, "搜${meta.unitLabel} / ${meta.equipLabel} / 材料，支持拼音")
            if (q.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuickCategory(AppIcons.Char, meta.unitLabel, "${meta.countCharacters} 位", Modifier.weight(1f)) {
                        onCategory(OverlayCategory.CHARACTERS)
                    }
                    QuickCategory(AppIcons.Chest, meta.equipLabel, "${meta.countEquipment} 件", Modifier.weight(1f)) {
                        onCategory(OverlayCategory.EQUIPMENT)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuickCategory(AppIcons.Guide, meta.setLabel, "${meta.countSets} 套", Modifier.weight(1f)) {
                        onCategory(OverlayCategory.SETS)
                    }
                    QuickCategory(AppIcons.Quest, "材料", "${meta.countMaterials} 项", Modifier.weight(1f)) {
                        onCategory(OverlayCategory.MATERIALS)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuickCategory(AppIcons.Build, "工具", "行动轴 · 面板 · 查询", Modifier.weight(1f)) {
                        onCategory(OverlayCategory.TOOLS)
                    }
                    Spacer(Modifier.weight(1f))
                }
                if (com.gameshelper.app.wiki.WikiFeatures.SHOW_GUIDES) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        QuickCategory(AppIcons.Open, "攻略", "${meta.countGuides} 篇", Modifier.weight(1f)) {
                            onCategory(OverlayCategory.GUIDES)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            } else if (hits.isEmpty()) {
                Text(
                    "没有找到相关内容",
                    color = Sub,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 18.dp)
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Column(Modifier.fillMaxWidth()) {
                    hits.forEachIndexed { i, hit ->
                        QuickHitRow(
                            hit, kindLabel(hit.entityType, meta),
                            iconMap["${hit.entityType}:${hit.entityId}"].orEmpty(),
                            i != hits.lastIndex
                        ) { onOpenHit(hit) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCategory(
    icon: ImageVector,
    label: String,
    count: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(count, color = Sub, fontSize = 11.sp)
        }
    }
}

@Composable
private fun QuickHitRow(hit: SearchHit, kind: String, iconPath: String, showDivider: Boolean, onClick: () -> Unit) {
    val charType = hit.entityType == com.gameshelper.app.wiki.WikiTypes.CHARACTER
    val equipType = hit.entityType == com.gameshelper.app.wiki.WikiTypes.EQUIPMENT
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconPath.isNotBlank()) {
                WikiIcon(
                    path = iconPath,
                    width = if (equipType) 24.dp else 30.dp,
                    height = if (equipType) 32.dp else 30.dp,
                    placeholderText = hit.name,
                    shape = if (charType) RoundedCornerShape(8.dp) else RoundedCornerShape(6.dp),
                    fit = !charType,
                    contentDescription = hit.name
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(hit.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hit.extra.isNotBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(hit.extra, color = Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(kind, color = Sub, fontSize = 11.sp)
        }
        if (showDivider) Hairline()
    }
}

// ---------- 列表 ----------

private const val ALL_TAB = "全部"

@Composable
private fun OverlayChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Color(0xFFE3F5F2) else Color(0xFFF3F4F6))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Accent else Sub,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun OverlayChips(tabs: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            OverlayChip(tab, selected == tab) { onSelect(tab) }
        }
    }
}

@Composable
private fun ListPanel(
    repo: WikiRepository,
    meta: WikiMeta,
    category: OverlayCategory,
    blurEnabled: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onOpen: (OverlayTarget) -> Unit
) {
    val maxListHeight = (panelMaxHeight() - 56.dp).coerceAtLeast(160.dp)

    // 各分类独立的筛选状态；重进列表时重置
    var rarity by remember(category) { mutableStateOf(ALL_TAB) }
    var path by remember(category) { mutableStateOf(ALL_TAB) }
    var group by remember(category) { mutableStateOf(ALL_TAB) }

    val rarityTabs = remember(category) {
        when (category) {
            OverlayCategory.CHARACTERS -> listOf(ALL_TAB, "5星", "4星")
            OverlayCategory.EQUIPMENT -> listOf(ALL_TAB, "5星", "4星", "3星")
            OverlayCategory.MATERIALS -> listOf(ALL_TAB, "5星", "4星", "3星", "2星", "1星")
            else -> emptyList()
        }
    }
    val pathTabs = remember(repo, category) {
        when (category) {
            OverlayCategory.CHARACTERS -> listOf(ALL_TAB) + repo.characterPaths()
            OverlayCategory.EQUIPMENT -> listOf(ALL_TAB) + repo.equipmentPaths()
            else -> emptyList()
        }
    }
    val groupTabs = remember(repo, category) {
        when (category) {
            OverlayCategory.SETS -> listOf(ALL_TAB) + repo.setCategories()
            OverlayCategory.MATERIALS -> listOf(ALL_TAB) + repo.materialTypes()
            else -> emptyList()
        }
    }
    val chipRows = when (category) {
        OverlayCategory.CHARACTERS, OverlayCategory.EQUIPMENT, OverlayCategory.MATERIALS -> 2
        OverlayCategory.SETS -> 1
        else -> 0
    }
    val listMax = (maxListHeight - (chipRows * 28).dp).coerceAtLeast(140.dp)
    val rarityVal = rarity.takeIf { it != ALL_TAB }?.removeSuffix("星")?.toIntOrNull()
    val pathVal = path.takeIf { it != ALL_TAB }
    val groupVal = group.takeIf { it != ALL_TAB }
    val title = category.label(meta)

    PanelSurface(blurEnabled) {
        when (category) {
            OverlayCategory.CHARACTERS -> {
                val list = remember(repo, rarity, path) {
                    repo.listCharacters(rarity = rarityVal, path = pathVal)
                }
                PanelHeader(title = title, onBack = onBack, onCollapse = onClose, trailing = "${list.size} 位")
                OverlayChips(rarityTabs, rarity) { rarity = it }
                OverlayChips(pathTabs, path) { path = it }
                if (list.isEmpty()) {
                    EmptyLine("没有符合条件的${meta.unitLabel}")
                } else {
                    LazyColumn(Modifier.heightIn(max = listMax), contentPadding = PaddingValues(bottom = 6.dp)) {
                        itemsIndexed(list, key = { _, c -> c.id }) { i, c ->
                            OCharRow(c, i != list.lastIndex) { onOpen(OverlayTarget.Char(c.id)) }
                        }
                    }
                }
            }
            OverlayCategory.EQUIPMENT -> {
                val list = remember(repo, rarity, path) {
                    repo.listEquipment(rarity = rarityVal, path = pathVal)
                }
                PanelHeader(title = title, onBack = onBack, onCollapse = onClose, trailing = "${list.size} 件")
                OverlayChips(rarityTabs, rarity) { rarity = it }
                OverlayChips(pathTabs, path) { path = it }
                if (list.isEmpty()) {
                    EmptyLine("没有符合条件的${meta.equipLabel}")
                } else {
                    LazyColumn(Modifier.heightIn(max = listMax), contentPadding = PaddingValues(bottom = 6.dp)) {
                        itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                            OEquipRow(e, i != list.lastIndex) { onOpen(OverlayTarget.Equip(e.id)) }
                        }
                    }
                }
            }
            OverlayCategory.SETS -> {
                val list = remember(repo, group) { repo.listSets(category = groupVal) }
                PanelHeader(title = title, onBack = onBack, onCollapse = onClose, trailing = "${list.size} 套")
                OverlayChips(groupTabs, group) { group = it }
                if (list.isEmpty()) {
                    EmptyLine("没有符合条件的${meta.setLabel}")
                } else {
                    LazyColumn(Modifier.heightIn(max = listMax), contentPadding = PaddingValues(bottom = 6.dp)) {
                        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
                            OSetRow(s, i != list.lastIndex) { onOpen(OverlayTarget.Set(s.id)) }
                        }
                    }
                }
            }
            OverlayCategory.MATERIALS -> {
                val list = remember(repo, group, rarity) {
                    repo.listMaterials(matType = groupVal, rarity = rarityVal)
                }
                PanelHeader(title = title, onBack = onBack, onCollapse = onClose, trailing = "${list.size} 项")
                OverlayChips(groupTabs, group) { group = it }
                OverlayChips(rarityTabs, rarity) { rarity = it }
                if (list.isEmpty()) {
                    EmptyLine("没有符合条件的材料")
                } else {
                    LazyColumn(Modifier.heightIn(max = listMax), contentPadding = PaddingValues(bottom = 6.dp)) {
                        itemsIndexed(list, key = { _, m -> m.id }) { i, m ->
                            OMatRow(m, i != list.lastIndex) { onOpen(OverlayTarget.Mat(m.id)) }
                        }
                    }
                }
            }
            OverlayCategory.GUIDES -> {
                val list = remember(repo) { repo.listGuides() }
                PanelHeader(title = title, onBack = onBack, onCollapse = onClose, trailing = "${list.size} 篇")
                LazyColumn(Modifier.heightIn(max = listMax), contentPadding = PaddingValues(bottom = 6.dp)) {
                    itemsIndexed(list, key = { _, g -> g.id }) { i, g ->
                        OGuideRow(g, i != list.lastIndex) { onOpen(OverlayTarget.Guide(g.id)) }
                    }
                }
            }
            OverlayCategory.TOOLS -> {
                PanelHeader(title = title, onBack = onBack, onCollapse = onClose)
                OverlayToolsPanel(repo, subPanelMaxHeight())
            }
        }
    }
}

// ---------- 工具（悬浮窗独立工具栏） ----------

@Composable
private fun OverlayToolsPanel(repo: WikiRepository, maxHeight: Dp) {
    val ctx = LocalContext.current.applicationContext
    var hsrReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { HsrData.ensure(ctx) }
            runCatching { HsrCommunityData.ensure(ctx) }
        }
        hsrReady = true
    }
    var tool by remember { mutableStateOf("home") }

    when (tool) {
        "speed" -> {
            ToolBackRow("行动轴", "编队 · 自动轴 / 手动排轴 · 敌人 · 伤害") { tool = "home" }
            OverlayAxisTool(repo, maxHeight - 46.dp)
        }
        "panel" -> {
            ToolBackRow("角色面板计算", "按等级查看角色基础属性") { tool = "home" }
            SubScrollBox(maxHeight - 46.dp) { OverlayPanelCalcTool(repo) }
        }
        "speedcalc" -> {
            ToolBackRow("配速", "输入速度计算行动值与轮次次数") { tool = "home" }
            SubScrollBox(maxHeight - 46.dp) { OverlaySpeedTool() }
        }
        "roster" -> {
            ToolBackRow("我的角色", "角色仓库 · 配装与面板") { tool = "home" }
            if (hsrReady) SubScrollBox(maxHeight - 46.dp) { OverlayHsrRosterTool() } else ToolLoadingLine()
        }
        "train" -> {
            ToolBackRow("养成规划", "目标等级经验 · 信用点 · 材料缺口") { tool = "home" }
            if (hsrReady) OverlayTrainPlanTool(maxHeight - 46.dp) else ToolLoadingLine()
        }
        "relics" -> {
            ToolBackRow("遗器库", "已录入的遗器") { tool = "home" }
            if (hsrReady) SubScrollBox(maxHeight - 46.dp) { OverlayHsrRelicTool() } else ToolLoadingLine()
        }
        "relicScore" -> {
            ToolBackRow("遗器评分", "有效词条 · 评级 · 强化建议") { tool = "home" }
            if (hsrReady) OverlayRelicScoreTool(repo, maxHeight - 46.dp) else ToolLoadingLine()
        }
        "buildCompare" -> {
            ToolBackRow("配装对比", "两套配装方案的面板差值") { tool = "home" }
            if (hsrReady) OverlayBuildCompareTool(maxHeight - 46.dp) else ToolLoadingLine()
        }
        "odyssey" -> {
            ToolBackRow("我见奇旅", "当前规划摘要") { tool = "home" }
            if (hsrReady) SubScrollBox(maxHeight - 46.dp) { OverlayHsrOdysseyTool() } else ToolLoadingLine()
        }
        "endgame" -> {
            ToolBackRow("高难关卡", "当期机制 · 敌人与弱点") { tool = "home" }
            OverlayEndgameTool(maxHeight - 46.dp)
        }
        "videos" -> {
            ToolBackRow("攻略视频", "压金 / 竞速 / 满星攻略") { tool = "home" }
            if (hsrReady) SubScrollBox(maxHeight - 46.dp) { OverlayHsrVideosTool() } else ToolLoadingLine()
        }
        "records" -> {
            ToolBackRow("角色顶分", "顶分阵容快照") { tool = "home" }
            if (hsrReady) SubScrollBox(maxHeight - 46.dp) { OverlayHsrRecordsTool() } else ToolLoadingLine()
        }
        "gacha" -> {
            ToolBackRow("抽卡分析", "本机归档的出金率与卡池统计") { tool = "home" }
            OverlayGachaAnalyzeTool(maxHeight - 46.dp)
        }
        "gachaPlan" -> {
            ToolBackRow("抽卡规划", "垫抽 · 保底状态 · 所需抽数") { tool = "home" }
            OverlayGachaPlanTool(maxHeight - 46.dp)
        }
        "backup" -> {
            ToolBackRow("存档管理", "导出 / 恢复本地备份") { tool = "home" }
            OverlayBackupTool(maxHeight - 46.dp)
        }
        else -> SubScrollBox(maxHeight - 40.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                MenuGroupLabel("角色与装备")
                ToolMenuRow("角色面板计算", "按等级查看角色基础属性") { tool = "panel" }
                ToolMenuRow("我的角色", "角色仓库 · 完整面板 · 配装") { tool = "roster" }
                ToolMenuRow("养成规划", "目标等级经验 · 信用点 · 材料缺口") { tool = "train" }
                ToolMenuRow("遗器库", "已录入的遗器") { tool = "relics" }
                ToolMenuRow("遗器评分", "有效词条 · 评级 · 强化建议") { tool = "relicScore" }
                ToolMenuRow("配装对比", "两套配装方案的面板差值") { tool = "buildCompare" }
                MenuGroupLabel("队伍与攻略")
                ToolMenuRow("行动轴", "编队 · 自动轴 / 手动排轴 · 敌人 · 伤害") { tool = "speed" }
                ToolMenuRow("配速", "输入速度计算行动值与轮次次数") { tool = "speedcalc" }
                ToolMenuRow("我见奇旅", "当前规划摘要") { tool = "odyssey" }
                ToolMenuRow("高难关卡", "当期机制 · 敌人与弱点") { tool = "endgame" }
                ToolMenuRow("攻略视频", "压金 / 竞速 / 满星攻略") { tool = "videos" }
                ToolMenuRow("角色顶分", "顶分阵容快照") { tool = "records" }
                MenuGroupLabel("抽卡与数据")
                ToolMenuRow("抽卡分析", "本机归档的出金率与卡池统计") { tool = "gacha" }
                ToolMenuRow("抽卡规划", "垫抽 · 保底状态 · 所需抽数") { tool = "gachaPlan" }
                ToolMenuRow("存档管理", "导出 / 恢复本地备份") { tool = "backup" }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ToolBackRow(title: String, desc: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onBack).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹ 工具", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(8.dp))
            Text(title, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(desc, color = Dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Hairline()
    }
}

@Composable
private fun MenuGroupLabel(label: String) {
    Text(
        label, color = Dim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun ToolMenuRow(title: String, desc: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(desc, color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
    }
    Hairline()
}

@Composable
private fun ToolLoadingLine() {
    Text("数据加载中…", color = Sub, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp))
}

@Composable
private fun OverlayPanelCalcTool(repo: WikiRepository) {
    val characters = remember(repo) { repo.listCharacters().filter { it.baseHp > 0 } }
    var charId by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableStateOf(80f) }
    var showPicker by remember { mutableStateOf(false) }
    val ch = characters.firstOrNull { it.id == charId }

    if (showPicker) {
        // 悬浮窗运行在 Service 中：Compose Dialog 需要 Activity window token，在这里会 BadToken 崩溃。
        // 直接在悬浮面板内切换为角色选择列表。
        OverlayCharPicker(
            characters = characters,
            onPick = { charId = it; showPicker = false },
            onDismiss = { showPicker = false }
        )
        Spacer(Modifier.height(10.dp))
        return
    }

    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showPicker = true }
                .background(Color(0xFFF3F4F6), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (ch != null) {
                WikiIcon(path = ch.icon, width = 24.dp, height = 24.dp, placeholderText = ch.name, shape = RoundedCornerShape(6.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(ch?.name ?: "选择角色", color = if (ch == null) Sub else Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("切换", color = Accent, fontSize = 11.sp)
        }
        if (ch != null) {
            Spacer(Modifier.height(6.dp))
            Text("等级：${level.toInt()}", color = Sub, fontSize = 11.sp)
            Slider(
                value = level,
                onValueChange = { level = it },
                valueRange = 1f..80f,
                steps = 78,
                colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = Color(0xFFE5E7EB))
            )
            val anchors = remember(ch) { StatsMath.parseAnchors(ch.growthJson, ch.baseHp, ch.baseAtk, ch.baseDef) }
            val st = remember(ch, level) { StatsMath.statsAtLevel(anchors, level.toInt(), ch.baseSpd) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayStatCell("生命", st.hp.toString(), Modifier.weight(1f))
                OverlayStatCell("攻击", st.atk.toString(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayStatCell("防御", st.def.toString(), Modifier.weight(1f))
                OverlayStatCell("速度", st.spd.toString(), Modifier.weight(1f))
            }
            if (ch.energy > 0) {
                Spacer(Modifier.height(6.dp))
                Text("终结技能量 ${ch.energy} 点", color = Sub, fontSize = 11.sp)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun OverlayStatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Sub, fontSize = 10.sp)
    }
}

@Composable
private fun OverlayCharPicker(
    characters: List<WikiCharacter>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, characters) {
        if (query.isBlank()) characters
        else characters.filter { it.name.contains(query, ignoreCase = true) }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("选择角色", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    "取消", color = Sub, fontSize = 12.sp,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索", fontSize = 12.sp, color = Sub) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = Ink),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Column(Modifier.fillMaxWidth()) {
                filtered.forEach { c ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(c.id) }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WikiIcon(path = c.icon, width = 24.dp, height = 24.dp, placeholderText = c.name, shape = RoundedCornerShape(6.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(c.name, color = Ink, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private class OSpeedRow {
    var name by mutableStateOf("")
    var spd by mutableStateOf("")
}

@Composable
private fun OverlaySpeedTool() {
    val rows = remember { mutableStateListOf(OSpeedRow(), OSpeedRow(), OSpeedRow(), OSpeedRow()) }
    Column(Modifier.padding(horizontal = 12.dp)) {
        rows.forEachIndexed { idx, row ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                OutlinedTextField(
                    value = row.name,
                    onValueChange = { row.name = it },
                    placeholder = { Text("角色${idx + 1}", fontSize = 10.sp, color = Sub) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Ink),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                OutlinedTextField(
                    value = row.spd,
                    onValueChange = { row.spd = it.filter { c -> c.isDigit() || c == '.' } },
                    placeholder = { Text("速度", fontSize = 10.sp, color = Sub) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Ink),
                    modifier = Modifier.width(64.dp)
                )
                Text(
                    "×", color = Sub, fontSize = 13.sp,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clickable { if (rows.size > 1) rows.removeAt(idx) }
                )
            }
        }
        Text(
            "+ 添加", color = Accent, fontSize = 12.sp,
            modifier = Modifier
                .padding(vertical = 6.dp)
                .clickable { rows.add(OSpeedRow()) }
        )
        val entries = rows.mapNotNull { r ->
            val spd = r.spd.toDoubleOrNull()
            if (spd != null && spd > 0) Triple(r.name.ifBlank { "角色" }, spd, StatsMath.actionValue(spd)) else null
        }.sortedBy { it.third }
        if (entries.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF9FAFB), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                entries.forEachIndexed { i, (name, spd, av) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(16.dp))
                        Text(name, color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("%.1f".format(av), color = Sub, fontSize = 11.sp, modifier = Modifier.width(48.dp))
                        Text(
                            listOf(1, 2, 3).map { c -> (StatsMath.actionsWithin(spd, c * 150.0) + 1).toString() }.joinToString("/"),
                            color = Sub, fontSize = 11.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("AV = 10000 / 速度；行动 = 前 1/2/3 轮次数（含开局）。134.8 → 2 轮 3 动。", color = Sub, fontSize = 10.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun OCharRow(ch: WikiCharacter, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = ch.icon,
                width = 30.dp,
                height = 30.dp,
                placeholderText = ch.name,
                shape = RoundedCornerShape(7.dp),
                contentDescription = ch.name
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(4.dp))
                    Text(rarityStars(ch.rarity), color = Gold, fontSize = 9.sp)
                }
                Spacer(Modifier.height(1.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(elementColor(ch.element), size = 5)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        listOf(ch.path, ch.element).filter { it.isNotEmpty() }.joinToString(" · "),
                        color = Sub,
                        fontSize = 11.sp
                    )
                }
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
        }
        if (showDivider) Box(Modifier.padding(start = 16.dp)) { Hairline() }
    }
}

@Composable
private fun OEquipRow(eq: WikiEquipment, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = eq.icon,
                width = 26.dp,
                height = 36.dp,
                placeholderText = eq.name,
                shape = RoundedCornerShape(5.dp),
                fit = true,
                contentDescription = eq.name
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(eq.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(4.dp))
                    Text(rarityStars(eq.rarity), color = Gold, fontSize = 9.sp)
                }
                Spacer(Modifier.height(1.dp))
                Text(
                    listOf(eq.path, eq.skillName).filter { it.isNotEmpty() }.joinToString(" · "),
                    color = Sub,
                    fontSize = 11.sp
                )
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
        }
        if (showDivider) Box(Modifier.padding(start = 16.dp)) { Hairline() }
    }
}

@Composable
private fun OSetRow(set: WikiSet, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = set.icon,
                width = 30.dp,
                height = 30.dp,
                placeholderText = set.name,
                shape = RoundedCornerShape(7.dp),
                fit = true,
                contentDescription = set.name
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(set.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(5.dp))
                    Text(set.category, color = Sub, fontSize = 10.sp)
                }
                Spacer(Modifier.height(1.dp))
                Text(
                    set.twoPiece.ifEmpty { set.fourPiece }.replace("\n", " ").ifEmpty { "套装效果见详情" },
                    color = Sub,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
        }
        if (showDivider) Box(Modifier.padding(start = 16.dp)) { Hairline() }
    }
}

@Composable
private fun OMatRow(m: WikiMaterial, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WikiIcon(
                path = m.icon,
                width = 28.dp,
                height = 28.dp,
                placeholderText = m.name,
                shape = RoundedCornerShape(7.dp),
                fit = true,
                contentDescription = m.name
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(4.dp))
                    Text(rarityStars(m.rarity), color = Gold, fontSize = 9.sp)
                }
                Spacer(Modifier.height(1.dp))
                Text(m.matType.ifEmpty { "材料" }, color = Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(AppIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
        }
        if (showDivider) Box(Modifier.padding(start = 16.dp)) { Hairline() }
    }
}

@Composable
private fun OGuideRow(g: WikiGuide, showDivider: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(g.title, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(1.dp))
                Text(listOf(g.source, g.category).filter { it.isNotEmpty() }.joinToString(" · "), color = Sub, fontSize = 11.sp)
            }
            Icon(AppIcons.Open, contentDescription = null, tint = Dim, modifier = Modifier.size(15.dp))
        }
        if (showDivider) Box(Modifier.padding(start = 16.dp)) { Hairline() }
    }
}

// ---------- 详情 ----------

@Composable
private fun DetailPanel(
    repo: WikiRepository,
    meta: WikiMeta,
    target: OverlayTarget?,
    blurEnabled: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val maxHeight = (panelMaxHeight() - 56.dp).coerceAtLeast(160.dp)
    val title = when (target) {
        is OverlayTarget.Char -> "${meta.unitLabel}详情"
        is OverlayTarget.Equip -> "${meta.equipLabel}详情"
        is OverlayTarget.Set -> "${meta.setLabel}详情"
        is OverlayTarget.Mat -> "材料详情"
        is OverlayTarget.Guide -> "攻略"
        null -> ""
    }
    val scrollMod = Modifier
        .fillMaxWidth()
        .heightIn(max = maxHeight)
        .verticalScroll(rememberScrollState())
        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)

    PanelSurface(blurEnabled) {
        PanelHeader(title = title, onBack = onBack, onCollapse = onClose)
        key(target) {
            when (target) {
                null -> Unit
                is OverlayTarget.Char -> {
                    val ch = remember(repo, target.id) { repo.getCharacter(target.id) }
                    val builds = remember(repo, target.id) { repo.getBuilds(target.id) }
                    val loadout = remember(repo, target.id) { repo.getLoadout(target.id) }
                    val eidolons = remember(repo, target.id) { repo.getEidolons(target.id) }
                    if (ch == null) {
                        EmptyLine("条目不存在")
                    } else {
                        val hasLoadout = loadout != null && (loadout.lightcones.isNotEmpty() || loadout.relics.isNotEmpty() || loadout.teams.isNotEmpty())
                        Column(scrollMod) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WikiIcon(
                                    path = ch.icon,
                                    width = 46.dp,
                                    height = 46.dp,
                                    placeholderText = ch.name,
                                    shape = RoundedCornerShape(10.dp),
                                    contentDescription = ch.name
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        listOf(rarityWord(ch.rarity), ch.path, ch.element).filter { it.isNotEmpty() }.joinToString(" · "),
                                        color = Sub,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(ch.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                                    if (ch.titleText.isNotEmpty()) {
                                        Text("「${ch.titleText}」", color = Sub, fontSize = 11.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            OverlayInfoRow("稀有度", rarityWord(ch.rarity) + if (ch.limited) " · 限定" else " · 常驻")
                            OverlayInfoRow("命途", ch.path.ifEmpty { "—" })
                            OverlayInfoRow("属性", ch.element.ifEmpty { "—" })
                            OverlayInfoRow("实装版本", ch.version.ifEmpty { "—" })
                            if (ch.cv.isNotEmpty()) OverlayInfoRow("CV", ch.cv)
                            OverlayInfoRow("关键词", ch.tags.ifEmpty { "—" }, divider = eidolons.isNotEmpty() || builds.isNotEmpty() || hasLoadout || ch.role.isNotEmpty() || ch.notes.isNotEmpty())
                            if (eidolons.isNotEmpty()) OverlayEidolonSection(eidolons)
                            OverlayLoadoutSection(builds, loadout, meta, { repo.equipmentIcon(it) }, { repo.characterIcon(it) })
                            if (ch.role.isNotEmpty()) OverlaySubSection("角色定位", ch.role)
                            if (ch.notes.isNotEmpty()) OverlaySubSection("角色介绍", ch.notes)
                            Spacer(Modifier.height(14.dp))
                            OverlayActionButton("打开原页面") { openUrl(context, ch.sourceUrl) }
                        }
                    }
                }
                is OverlayTarget.Equip -> {
                    val eq = remember(repo, target.id) { repo.getEquipment(target.id) }
                    if (eq == null) {
                        EmptyLine("条目不存在")
                    } else {
                        Column(scrollMod) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WikiIcon(
                                    path = eq.icon,
                                    width = 44.dp,
                                    height = 60.dp,
                                    placeholderText = eq.name,
                                    shape = RoundedCornerShape(6.dp),
                                    fit = true
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        listOf(eq.kind.ifEmpty { meta.equipLabel }, rarityWord(eq.rarity), eq.path).filter { it.isNotEmpty() }.joinToString(" · "),
                                        color = Sub,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(eq.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            OverlayInfoRow("技能名称", eq.skillName.ifEmpty { "—" })
                            val stats = buildString {
                                if (eq.hp > 0) append("生命 ${eq.hp}")
                                if (eq.atk > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append("攻击 ${eq.atk}")
                                }
                                if (eq.def > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append("防御 ${eq.def}")
                                }
                            }
                            if (stats.isNotEmpty()) OverlayInfoRow("80 级属性", stats)
                            if (eq.obtain.isNotEmpty()) OverlayInfoRow("获取方式", eq.obtain)
                            OverlayInfoRow("实装版本", eq.version.ifEmpty { "—" })
                            OverlayInfoRow("关键词", eq.tags.ifEmpty { "—" }, divider = false)
                            OverlaySubSection("技能效果", eq.skillEffect.ifEmpty { "该条目暂无效果描述（以游戏内为准）。" })
                            if (eq.notes.isNotEmpty()) OverlaySubSection("背景故事", eq.notes)
                            Spacer(Modifier.height(14.dp))
                            OverlayActionButton("打开原页面") { openUrl(context, eq.sourceUrl) }
                        }
                    }
                }
                is OverlayTarget.Set -> {
                    val s = remember(repo, target.id) { repo.getSet(target.id) }
                    if (s == null) {
                        EmptyLine("条目不存在")
                    } else {
                        Column(scrollMod) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WikiIcon(
                                    path = s.icon,
                                    width = 46.dp,
                                    height = 46.dp,
                                    placeholderText = s.name,
                                    shape = RoundedCornerShape(10.dp),
                                    fit = true,
                                    contentDescription = s.name
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        listOf(s.category, if (s.version.isNotEmpty()) "v${s.version}" else "").filter { it.isNotEmpty() }.joinToString(" · "),
                                        color = Sub,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(s.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            if (s.obtain.isNotEmpty()) OverlayInfoRow("获取方式", s.obtain)
                            OverlayInfoRow("实装版本", s.version.ifEmpty { "—" })
                            OverlayInfoRow("关键词", s.tags.ifEmpty { "—" }, divider = false)
                            OverlaySubSection("2 件套效果", s.twoPiece.ifEmpty { "—" })
                            if (s.fourPiece.isNotEmpty()) OverlaySubSection("4 件套效果", s.fourPiece)
                            if (s.pieces.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Text("套装部件", color = Sub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(4.dp))
                                s.pieces.forEachIndexed { index, piece ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                                        Text(piece.slot, color = Sub, fontSize = 11.sp, modifier = Modifier.width(50.dp).padding(top = 1.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(piece.name.ifEmpty { "—" }, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            if (piece.desc.isNotEmpty()) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(piece.desc, color = Sub, fontSize = 12.sp, lineHeight = 17.sp)
                                            }
                                        }
                                    }
                                    if (index != s.pieces.lastIndex) Hairline()
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            OverlayActionButton("打开原页面") { openUrl(context, s.sourceUrl) }
                        }
                    }
                }
                is OverlayTarget.Mat -> {
                    val m = remember(repo, target.id) { repo.getMaterial(target.id) }
                    if (m == null) {
                        EmptyLine("条目不存在")
                    } else {
                        Column(scrollMod) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WikiIcon(
                                    path = m.icon,
                                    width = 44.dp,
                                    height = 44.dp,
                                    placeholderText = m.name,
                                    shape = RoundedCornerShape(10.dp),
                                    fit = true,
                                    contentDescription = m.name
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        listOf(m.matType.ifEmpty { "材料" }, rarityWord(m.rarity)).joinToString(" · "),
                                        color = Sub,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(m.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            OverlayInfoRow("类型", m.matType.ifEmpty { "—" })
                            OverlayInfoRow("稀有度", rarityWord(m.rarity))
                            OverlayInfoRow("实装版本", m.version.ifEmpty { "—" }, divider = false)
                            OverlaySubSection("用途描述", m.description.ifEmpty { "—" })
                            if (m.notes.isNotEmpty()) OverlaySubSection("介绍", m.notes)
                            OverlaySubSection("获取方式", m.obtain.ifEmpty { "—" })
                            Spacer(Modifier.height(14.dp))
                            OverlayActionButton("打开原页面") { openUrl(context, m.sourceUrl) }
                        }
                    }
                }
                is OverlayTarget.Guide -> {
                    val g = remember(repo, target.id) { repo.getGuide(target.id) }
                    if (g == null) {
                        EmptyLine("条目不存在")
                    } else {
                        Column(scrollMod) {
                            Text(listOf(g.source, g.category).filter { it.isNotEmpty() }.joinToString(" · "), color = Sub, fontSize = 12.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(g.title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp)
                            if (g.description.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(g.description, color = Ink, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                            Spacer(Modifier.height(14.dp))
                            OverlayActionButton("打开链接") { openUrl(context, g.url) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayEidolonSection(eidolons: List<WikiEidolon>) {
    var selected by remember(eidolons) { mutableStateOf(0) }
    val cur = eidolons[selected.coerceIn(0, eidolons.lastIndex)]
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("星魂", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text("【${cur.idx}】${cur.name}", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        eidolons.forEachIndexed { i, e ->
            val active = i == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { selected = i }.padding(1.dp)
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .then(if (active) Modifier.border(2.dp, Accent, RoundedCornerShape(8.dp)) else Modifier)
                        .padding(1.dp)
                ) {
                    WikiIcon(
                        path = e.icon,
                        width = 38.dp,
                        height = 38.dp,
                        placeholderText = "${e.idx}",
                        shape = RoundedCornerShape(6.dp)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "【${e.idx}】",
                    color = if (active) Accent else Sub,
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
    if (cur.description.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(cur.description, color = Sub, fontSize = 11.sp, lineHeight = 17.sp)
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun OverlayLoadoutSection(
    builds: List<WikiBuild>,
    loadout: WikiLoadout?,
    meta: WikiMeta,
    equipmentIcon: (String) -> String,
    characterIcon: (String) -> String
) {
    val hasBuilds = builds.isNotEmpty()
    val mys = loadout
    val hasMys = mys != null && (mys.lightcones.isNotEmpty() || mys.relics.isNotEmpty() || mys.teams.isNotEmpty())
    if (!hasBuilds && !hasMys) return

    var selected by remember(builds) { mutableStateOf(0) }
    val build = builds.getOrNull(selected)
    val merged = remember(build, mys) {
        mergeLightCones(build, mys) { equipmentIcon(it) }
    }
    val mysHasLc = mys != null && mys.lightcones.isNotEmpty()

    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "推荐${meta.equipLabel}与配装",
            color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(
            when {
                hasBuilds && hasMys -> "BWIKI+米游社"
                hasBuilds -> "BWIKI"
                else -> "米游社"
            },
            color = Sub, fontSize = 10.sp
        )
    }
    if (builds.size > 1) {
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            builds.forEachIndexed { idx, b ->
                OverlayChip(b.buildName, idx == selected) { selected = idx }
            }
        }
    } else if (hasBuilds && build != null) {
        Spacer(Modifier.height(2.dp))
        Text("流派：${build.buildName}", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
    Spacer(Modifier.height(6.dp))

    // ---- 推荐光锥（整合、去重）----
    merged.forEachIndexed { idx, item ->
        val highlight = item.bwikiTag == "毕业" || (item.bwikiTag.isEmpty() && item.mysRating >= 5)
        val tag = item.bwikiTag.ifEmpty { if (hasBuilds && mysHasLc && item.mysRating > 0) "米游社" else "" }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (highlight) Color(0xFFEAF7F4) else Color(0xFFF6F7F8))
                .padding(horizontal = 7.dp, vertical = 5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!hasBuilds) {
                    Text(
                        "${idx + 1}",
                        color = if (highlight) Accent else Sub, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(14.dp)
                    )
                }
                WikiIcon(
                    path = item.icon,
                    width = 24.dp,
                    height = 32.dp,
                    placeholderText = item.names.firstOrNull().orEmpty(),
                    shape = RoundedCornerShape(4.dp),
                    fit = true
                )
                Spacer(Modifier.width(5.dp))
                if (tag.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                when {
                                    tag == "毕业" -> Accent
                                    tag == "可选" || tag == "米游社" -> Color(0xFFD3ECE7)
                                    else -> Color(0xFFE5E7EB)
                                }
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            tag,
                            color = if (tag == "毕业") Color.White else if (tag == "可选" || tag == "米游社") Accent else Sub,
                            fontSize = 9.sp, fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(Modifier.width(5.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        item.names.joinToString(" / "),
                        color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp
                    )
                    if (item.mysRating > 0 || item.stats.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.mysRating > 0) {
                                Text("★".repeat(item.mysRating.coerceIn(1, 5)), color = Gold, fontSize = 9.sp)
                                if (item.stats.isNotEmpty()) Spacer(Modifier.width(4.dp))
                            }
                            if (item.stats.isNotEmpty()) {
                                Text(item.stats.replace(" ", " · "), color = Sub, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
            val desc = item.summary.ifEmpty { item.reason }
            if (desc.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(desc, color = Sub, fontSize = 10.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    // ---- 推荐遗器与词条 ----
    val bRel = build != null && (build.relics.isNotEmpty() || build.stats.isNotEmpty())
    val mRel = mys != null && mys.relics.isNotEmpty()
    if (bRel || mRel) {
        Spacer(Modifier.height(8.dp))
        Text("推荐${meta.setLabel}与词条", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (bRel && build != null) {
            if (mRel) OverlaySourceTag("BWIKI 流派")
            build.relics.forEach { r ->
                Text(
                    listOf(r.type, r.name, r.count).filter { it.isNotEmpty() }.joinToString(" · "),
                    color = Sub, fontSize = 10.sp, lineHeight = 15.sp
                )
            }
            val order = listOf("躯干", "脚部", "位面球", "连结绳", "副词条")
            val keys = order.filter { build.stats[it].orEmpty().isNotEmpty() } + build.stats.keys.filter { it !in order }
            keys.forEach { k -> OverlayRelicLine(k, build.stats[k].orEmpty()) }
        }
        if (mRel && mys != null) {
            if (bRel) OverlaySourceTag("米游社 通用推荐")
            mys.relics.forEachIndexed { idx, r ->
                if (mys.relics.size > 1) {
                    Text("方案 ${idx + 1}", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
                if (r.tunnel.isNotEmpty()) OverlayRelicLine("隧洞遗器", r.tunnel)
                if (r.planet.isNotEmpty()) OverlayRelicLine("位面饰品", r.planet)
                if (r.rating > 0) OverlayRelicLine("推荐指数", "★".repeat(r.rating.coerceIn(1, 5)))
                if (r.main.isNotEmpty()) OverlayRelicLine("主词条", r.main.joinToString("\n"))
                if (r.sub.isNotEmpty()) OverlayRelicLine("副词条", r.sub)
            }
        }
    }

    // ---- 配队推荐 ----
    if (mys != null && mys.teams.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("配队推荐", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        mys.teams.forEach { team ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                Text(
                    team.role.ifEmpty { "队友" },
                    color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.width(52.dp).padding(top = 2.dp)
                )
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    team.members.forEach { m ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFFF3F6F8))
                                .padding(start = 2.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WikiIcon(
                                path = characterIcon(m),
                                width = 20.dp,
                                height = 20.dp,
                                placeholderText = m,
                                shape = RoundedCornerShape(5.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(m, color = Ink, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun OverlaySourceTag(text: String) {
    Spacer(Modifier.height(4.dp))
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFFEDEFF2))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(text, color = Sub, fontSize = 9.sp, fontWeight = FontWeight.Medium)
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun OverlayRelicLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = Sub, fontSize = 11.sp, modifier = Modifier.width(52.dp))
        Text(value, color = Ink, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun OverlayInfoRow(label: String, value: String, divider: Boolean = true) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
            Text(label, color = Sub, fontSize = 12.sp, modifier = Modifier.width(60.dp))
            Text(value, color = Ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
        }
        if (divider) Hairline()
    }
}

@Composable
private fun OverlaySubSection(label: String, body: String) {
    Spacer(Modifier.height(12.dp))
    Text(label, color = Sub, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(4.dp))
    Text(body, color = Ink, fontSize = 13.sp, lineHeight = 19.sp)
}

@Composable
private fun OverlayActionButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(42.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
    ) {
        Icon(AppIcons.Open, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(
        text = text,
        color = Sub,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
    )
}

// ---------- 悬浮窗「工具」：HSR 数据查询（我的角色 / 遗器库 / 光锥库 / 我见奇旅 / 攻略视频 / 角色顶分） ----------

@Composable
private fun OverlayHsrRosterTool() {
    val ctx = LocalContext.current.applicationContext
    val roster = remember { RosterStore(ctx).also { it.load() } }
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf<String?>(null) }
    val chosen = sel?.let { roster.get(it) }

    if (chosen != null) {
        val rc = chosen
        val ch = HsrData.character(rc.id)
        val panel = remember(rc) { runCatching { HsrPanel.compute(rc) }.getOrNull() }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { sel = null }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("‹ 角色列表", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                WikiIcon(
                    path = ch?.let { HsrData.characterIconPath(id = it.id) } ?: "",
                    width = 38.dp, height = 38.dp, placeholderText = ch?.name ?: rc.id, shape = RoundedCornerShape(9.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(ch?.name ?: rc.id, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Lv.${rc.level} 晋阶${rc.promotion}" +
                            (ch?.let { " · ${it.elementName} · ${it.pathName}" } ?: "") +
                            " · 星魂 ${rc.eidolon}",
                        color = Sub, fontSize = 10.sp
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (panel != null) {
                val stats = listOf(
                    "生命" to panel.display("hp"), "攻击" to panel.display("atk"),
                    "防御" to panel.display("def"), "速度" to panel.display("spd"),
                    "暴击率" to panel.display("critRate"), "暴击伤害" to panel.display("critDmg"),
                    "击破特攻" to panel.display("breakEffect"), "欢愉度" to panel.display("elation")
                )
                stats.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 5.dp)) {
                        pair.forEach { (label, value) -> OverlayStatCell(label, value, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(4.dp))
            } else {
                Text("面板计算失败（配装数据缺失，仅显示基础信息）", color = Gold, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
            }
            Text("光锥", color = Sub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            val lc = rc.lightcone
            Text(
                if (lc == null) "未佩戴" else (HsrData.lightcone(lc.id)?.name ?: lc.id) + " · Lv.${lc.level} · 叠影${lc.superimpose}",
                color = Ink, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Text("遗器", color = Sub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            var relicCount = 0
            for (slot in HsrStats.SLOT_ORDER) {
                val rel = rc.relics[slot] ?: continue
                relicCount++
                val piece = HsrData.piece(rel.pieceId)
                val set = piece?.let { HsrData.relicSet(it.setId)?.name }
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${set ?: "未知套装"} · ${HsrStats.SLOT_NAMES[slot] ?: slot}",
                            color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${piece?.name ?: rel.pieceId}  +${rel.level}",
                            color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text("${piece?.rarity ?: "?"}★", color = Gold, fontSize = 10.sp)
                }
            }
            if (relicCount == 0) Text("未穿戴遗器", color = Dim, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
        }
        return
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        OverlaySearchField(q, { q = it }, "搜索角色名")
        val list = remember(q) {
            val kw = q.trim()
            roster.characters.values.filter { rc ->
                val name = HsrData.character(rc.id)?.name ?: rc.id
                kw.isEmpty() || name.contains(kw, ignoreCase = true)
            }.sortedByDescending { HsrData.character(it.id)?.releaseOrder ?: 0 }
        }
        if (list.isEmpty()) {
            EmptyLine("没有符合条件的角色")
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                list.forEachIndexed { i, rc ->
                    val ch = HsrData.character(rc.id)
                    Row(
                        Modifier.fillMaxWidth().clickable { sel = rc.id }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WikiIcon(
                            path = ch?.let { HsrData.characterIconPath(id = it.id) } ?: "",
                            width = 28.dp, height = 28.dp, placeholderText = ch?.name ?: rc.id, shape = RoundedCornerShape(7.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch?.name ?: rc.id, color = Ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Lv.${rc.level} · 星魂${rc.eidolon} · " +
                                    (rc.lightcone?.let { HsrData.lightcone(it.id)?.name } ?: "无光锥") +
                                    " · 遗器${rc.relics.size}件",
                                color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (i != list.lastIndex) Hairline()
                }
            }
        }
    }
}

@Composable
private fun OverlayHsrRelicTool() {
    val ctx = LocalContext.current.applicationContext
    val roster = remember { RosterStore(ctx).also { it.load() } }
    val list = roster.relics
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        if (list.isEmpty()) {
            Text(
                "遗器库暂无录入。角色身上穿戴的遗器可在「我的角色」里查看。",
                color = Sub, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Text("共 ${list.size} 件", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                list.forEachIndexed { i, owned ->
                    val rel = owned.relic
                    val piece = HsrData.piece(rel.pieceId)
                    val set = piece?.let { HsrData.relicSet(it.setId)?.name }
                    val main = piece?.let { HsrData.mainAffixes[it.mainGroup]?.get(rel.mainAffix) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        WikiIcon(
                            path = HsrData.relicPieceIconPath(piece),
                            width = 28.dp, height = 28.dp, placeholderText = set?.take(1) ?: "遗", shape = RoundedCornerShape(7.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${set ?: "未知套装"} · ${piece?.name ?: rel.pieceId} +${rel.level}",
                                color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                (main?.let { HsrStats.typeLabel(it.type) + " " + HsrStats.formatAffixValue(it.type, it.base + it.step * rel.level) } ?: "主词条未知") +
                                    " · " + (owned.equippedBy?.let { HsrData.character(it)?.name ?: it }?.let { "穿戴：$it" } ?: "未穿戴"),
                                color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (i != list.lastIndex) Hairline()
                }
            }
        }
    }
}

@Composable
private fun OverlayHsrConeTool() {
    val ctx = LocalContext.current.applicationContext
    val roster = remember { RosterStore(ctx).also { it.load() } }
    val list = roster.lightcones
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        if (list.isEmpty()) {
            Text(
                "光锥库暂无录入。角色佩戴的光锥可在「我的角色」里查看。",
                color = Sub, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Text("共 ${list.size} 把", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                list.forEachIndexed { i, owned ->
                    val c = owned.cone
                    val info = HsrData.lightcone(c.id)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        WikiIcon(
                            path = HsrData.lightconeIconPath(c.id),
                            width = 28.dp, height = 28.dp, placeholderText = info?.name?.take(1) ?: "光", shape = RoundedCornerShape(7.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${info?.name ?: c.id} · Lv.${c.level} · 叠影${c.superimpose}",
                                color = Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                (info?.let { "${it.rarity}★ ${it.pathName}" } ?: "") + " · " +
                                    (owned.equippedBy?.let { HsrData.character(it)?.name ?: it }?.let { "穿戴：$it" } ?: "未穿戴"),
                                color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (i != list.lastIndex) Hairline()
                }
            }
        }
    }
}

@Composable
private fun OverlayHsrOdysseyTool() {
    val ctx = LocalContext.current.applicationContext
    val prefs = remember { ctx.getSharedPreferences("hsr_odyssey_planner", Context.MODE_PRIVATE) }
    val diffIdx = prefs.getInt("diff", 3)
    val diffLabel = listOf("2 队 · 4 幕", "3 队 · 6 幕", "4 队 · 8 幕", "6 队 · 12 幕").getOrElse(diffIdx) { "—" }
    val pool = remember { parseOdysseyIds(prefs.getString("pool", null)) }
    val stages = remember { parseOdysseyStages(prefs.getString("stages", null)) }
    val el = odysseyElementName(prefs.getString("banEl", "") ?: "")
    val path = odysseyPathName(prefs.getString("banPath", "") ?: "")

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(4.dp))
        Text("当前规划（在 App「我见奇旅」中保存）", color = Dim, fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        Text("难度：$diffLabel", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text("禁用属性：$el · 禁用命途：$path", color = Sub, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Text("出战池（${pool.size} 人）", color = Sub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        if (pool.isEmpty()) {
            Text("未选出战池", color = Dim, fontSize = 11.sp)
        } else {
            Text(
                pool.joinToString("、") { HsrData.character(it)?.name ?: it },
                color = Ink, fontSize = 11.sp, lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("逐幕配队", color = Sub, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(2.dp))
        if (stages.isEmpty()) {
            Text("还没有安排", color = Dim, fontSize = 11.sp)
        }
        for ((i, s) in stages.withIndex()) {
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("第${i + 1}幕", color = Sub, fontSize = 11.sp, modifier = Modifier.width(44.dp))
                Text(
                    (0..3).joinToString(" / ") { j ->
                        s.getOrNull(j)?.let { HsrData.character(it)?.name ?: it } ?: "—"
                    },
                    color = Ink, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun parseOdysseyIds(raw: String?): List<String> = runCatching {
    val a = JSONArray(raw ?: "[]")
    (0 until a.length()).mapNotNull { i -> if (a.isNull(i)) null else a.optString(i).ifBlank { null } }
}.getOrDefault(emptyList())

private fun parseOdysseyStages(raw: String?): List<List<String?>> = runCatching {
    val a = JSONArray(raw ?: "[]")
    (0 until a.length()).map { i ->
        val row = a.optJSONArray(i) ?: JSONArray()
        (0 until row.length()).map { j -> if (row.isNull(j)) null else row.optString(j).ifBlank { null } }
    }
}.getOrDefault(emptyList())

private fun odysseyElementName(code: String): String = when (code) {
    "Imaginary" -> "虚数"; "Physical" -> "物理"; "Fire" -> "火"; "Ice" -> "冰"
    "Thunder" -> "雷"; "Wind" -> "风"; "Quantum" -> "量子"
    else -> code.ifBlank { "无" }
}

private fun odysseyPathName(code: String): String = when (code) {
    "Rogue" -> "巡猎"; "Warrior" -> "毁灭"; "Mage" -> "智识"; "Shaman" -> "同谐"
    "Priest" -> "丰饶"; "Warlock" -> "虚无"; "Knight" -> "存护"; "Memory" -> "记忆"; "Elation" -> "欢愉"
    else -> code.ifBlank { "无" }
}

@Composable
private fun OverlayHsrVideosTool() {
    val ctx = LocalContext.current
    val videos = remember { HsrCommunityData.videos.toList() }
    var q by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ALL_TAB) }
    val kinds = remember { listOf(ALL_TAB) + videos.map { it.kind }.filter { it.isNotBlank() }.distinct() }
    val filtered = remember(q, kind) {
        val kw = q.trim()
        videos.filter { v ->
            (kind == ALL_TAB || v.kind == kind) &&
                (kw.isEmpty() || v.title.contains(kw, ignoreCase = true) || v.upName.contains(kw, ignoreCase = true))
        }
    }
    Column(Modifier.fillMaxWidth()) {
        OverlayChips(kinds, kind) { kind = it }
        Column(Modifier.padding(horizontal = 12.dp)) {
            OverlaySearchField(q, { q = it }, "搜标题 / UP 主")
            Text("共 ${filtered.size} 条 · 点击应用内播放", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(vertical = 3.dp))
        }
        if (filtered.isEmpty()) {
            EmptyLine("没有符合条件的攻略")
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                filtered.forEachIndexed { i, v ->
                    Column(
                        Modifier.fillMaxWidth().clickable {
                            OverlayNav.playVideo(ctx, v.bvid, v.title)
                        }.padding(vertical = 6.dp)
                    ) {
                        Text(
                            v.title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            listOfNotNull(
                                v.kind.takeIf { it.isNotBlank() },
                                v.mode.takeIf { it.isNotBlank() },
                                v.stage.takeIf { it.isNotBlank() },
                                v.gold.takeIf { it.isNotBlank() }
                            ).joinToString(" · "),
                            color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            listOfNotNull(
                                v.upName.takeIf { it.isNotBlank() },
                                v.date.takeIf { it.isNotBlank() },
                                v.cycles?.let { "${it}轮" },
                                v.av?.let { "AV $it" }
                            ).joinToString(" · "),
                            color = Dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (i != filtered.lastIndex) Hairline()
                }
            }
        }
    }
}

@Composable
private fun OverlayHsrRecordsTool() {
    val targets = remember { HsrCommunityData.targets.toList() }
    var sel by remember { mutableStateOf<Int?>(null) }
    val idx = sel
    if (idx != null && idx in targets.indices) {
        val t = targets[idx]
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth().clickable { sel = null }.padding(vertical = 6.dp)) {
                Text("‹ 顶分列表", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Text("${t.mode} · ${t.season} · ${t.stage}", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("${t.category} · ${t.totalRuns} 次样本 · 归档 ${t.archivedAt}", color = Sub, fontSize = 10.sp)
            Spacer(Modifier.height(4.dp))
            for ((ri, rec) in t.records.withIndex()) {
                Text(
                    rec.group + (if (rec.runsInGroup > 0) " ×${rec.runsInGroup}" else "") +
                        (if (rec.tag.isNotBlank()) " · ${rec.tag}" else ""),
                    color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 5.dp, bottom = 2.dp)
                )
                for (c in rec.lineup) {
                    Text(
                        c.name + (if (c.eidolon > 0) " E${c.eidolon}" else "") +
                            " · " + c.lightcone.ifBlank { "无光锥" } +
                            (if (c.superimposition > 0) " 叠${c.superimposition}" else ""),
                        color = Ink, fontSize = 11.sp, lineHeight = 15.sp
                    )
                }
                if (ri != t.records.lastIndex) {
                    Spacer(Modifier.height(4.dp))
                    Hairline()
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Text("共 ${targets.size} 组 · 点击查看阵容", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(vertical = 3.dp))
        if (targets.isEmpty()) {
            EmptyLine("暂无顶分数据")
        } else {
            Column(Modifier.fillMaxWidth()) {
                targets.forEachIndexed { i, t ->
                    Column(Modifier.fillMaxWidth().clickable { sel = i }.padding(vertical = 6.dp)) {
                        Text(
                            "${t.mode} · ${t.season}", color = Ink, fontSize = 12.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${t.stage} · ${t.category} · ${t.totalRuns} 次",
                            color = Sub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (i != targets.lastIndex) Hairline()
                }
            }
        }
    }
}
