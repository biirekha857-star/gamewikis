package com.gameshelper.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameshelper.app.ui.AppIcons
import com.gameshelper.app.ui.components.Hairline
import com.gameshelper.app.ui.components.InfoRow
import com.gameshelper.app.ui.components.EmptyStateCard
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.components.pagePadding
import com.gameshelper.app.ui.components.SectionTitle
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurfaceHi
import com.gameshelper.app.ui.theme.Dim
import com.gameshelper.app.ui.theme.Gold
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.UnifiedLightCone
import com.gameshelper.app.wiki.WikiBuild
import com.gameshelper.app.wiki.WikiEidolon
import com.gameshelper.app.wiki.WikiLightConePick
import com.gameshelper.app.wiki.WikiLoadout
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiRecommendedLightCone
import com.gameshelper.app.wiki.WikiRelicLoadout
import com.gameshelper.app.wiki.WikiRepository
import com.gameshelper.app.wiki.mergeLightCones

@Composable
fun CharacterDetailScreen(
    repo: WikiRepository,
    id: String,
    meta: WikiMeta,
    onBack: () -> Unit,
    onOpenEquipment: (String) -> Unit = {}
) {
    val ch = remember(repo, id) { repo.getCharacter(id) }
    val builds = remember(repo, id) { repo.getBuilds(id) }
    val loadout = remember(repo, id) { repo.getLoadout(id) }
    val eidolons = remember(repo, id) { repo.getEidolons(id) }
    if (ch == null) {
        MissingWikiDetail(onBack)
        return
    }
    DetailScaffold("${meta.unitLabel}详情", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WikiIcon(
                path = ch.icon,
                width = 66.dp,
                height = 66.dp,
                placeholderText = ch.name,
                shape = RoundedCornerShape(14.dp),
                contentDescription = ch.name
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    listOf(rarityWord(ch.rarity), ch.path, ch.element).filter { it.isNotEmpty() }.joinToString(" · "),
                    color = TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(ch.name, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                if (ch.titleText.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text("「${ch.titleText}」", color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        InfoRow("稀有度", rarityWord(ch.rarity) + if (ch.limited) " · 限定" else " · 常驻")
        InfoRow("命途", ch.path.ifEmpty { "—" })
        InfoRow("属性", ch.element.ifEmpty { "—" })
        InfoRow("阵营", ch.faction.ifEmpty { "—" })
        InfoRow("实装版本", ch.version.ifEmpty { "—" })
        InfoRow("中文 CV", ch.cv.ifEmpty { "—" })
        InfoRow("关键词", ch.tags.ifEmpty { "—" }, divider = false)

        if (ch.role.isNotEmpty()) TextSection("角色定位", ch.role)

        EidolonSection(eidolons)

        CharacterLoadoutSection(
            builds = builds,
            loadout = loadout,
            meta = meta,
            equipmentIcon = { repo.equipmentIcon(it) },
            characterIcon = { repo.characterIcon(it) },
            onOpenLightCone = { eqId -> if (repo.getEquipment(eqId) != null) onOpenEquipment(eqId) }
        )

        if (ch.notes.isNotEmpty()) TextSection("角色介绍", ch.notes)
        if (ch.soulTags.isNotEmpty()) TextSection("星魂关键词", ch.soulTags)

        SourceButton(ch.sourceUrl, meta.source)
    }
}

@Composable
fun EquipmentDetailScreen(repo: WikiRepository, id: String, meta: WikiMeta, onBack: () -> Unit) {
    val eq = remember(repo, id) { repo.getEquipment(id) }
    if (eq == null) {
        MissingWikiDetail(onBack)
        return
    }
    DetailScaffold("${meta.equipLabel}详情", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WikiIcon(
                path = eq.icon,
                width = 62.dp,
                height = 84.dp,
                placeholderText = eq.name,
                shape = RoundedCornerShape(8.dp),
                fit = true,
                contentDescription = eq.name
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    listOf(eq.kind.ifEmpty { meta.equipLabel }, rarityWord(eq.rarity), eq.path).filter { it.isNotEmpty() }.joinToString(" · "),
                    color = TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(eq.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        InfoRow("稀有度", rarityWord(eq.rarity))
        InfoRow("命途", eq.path.ifEmpty { "—" })
        InfoRow("技能名称", eq.skillName.ifEmpty { "—" })
        if (eq.hp > 0 || eq.atk > 0 || eq.def > 0) {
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
            InfoRow("80 级属性", stats)
        }
        InfoRow("获取方式", eq.obtain.ifEmpty { "—" })
        InfoRow("实装版本", eq.version.ifEmpty { "—" })
        InfoRow("关键词", eq.tags.ifEmpty { "—" }, divider = false)

        TextSection("技能效果", eq.skillEffect.ifEmpty { "该条目暂无效果描述（以游戏内为准）。" })
        if (eq.notes.isNotEmpty()) TextSection("背景故事", eq.notes)

        SourceButton(eq.sourceUrl, meta.source)
    }
}

@Composable
fun SetDetailScreen(repo: WikiRepository, id: String, meta: WikiMeta, onBack: () -> Unit) {
    val set = remember(repo, id) { repo.getSet(id) }
    if (set == null) {
        MissingWikiDetail(onBack)
        return
    }
    DetailScaffold("${meta.setLabel}详情", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WikiIcon(
                path = set.icon,
                width = 58.dp,
                height = 58.dp,
                placeholderText = set.name,
                shape = RoundedCornerShape(12.dp),
                fit = true,
                contentDescription = set.name
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    listOf(set.category, "v${set.version}".takeIf { set.version.isNotEmpty() } ?: "").filter { it.isNotEmpty() }.joinToString(" · "),
                    color = TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(set.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        InfoRow("类别", set.category.ifEmpty { "—" })
        InfoRow("实装版本", set.version.ifEmpty { "—" })
        InfoRow("获取方式", set.obtain.ifEmpty { "—" })
        InfoRow("关键词", set.tags.ifEmpty { "—" }, divider = false)

        TextSection("2 件套效果", set.twoPiece.ifEmpty { "—" })
        if (set.fourPiece.isNotEmpty()) TextSection("4 件套效果", set.fourPiece)

        if (set.pieces.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            SectionTitle("套装部件")
            Spacer(Modifier.height(6.dp))
            set.pieces.forEachIndexed { index, piece ->
                Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.Top) {
                    Text(piece.slot, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(56.dp).padding(top = 2.dp))
                    Column(Modifier.weight(1f)) {
                        Text(piece.name.ifEmpty { "—" }, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        if (piece.desc.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(piece.desc, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
                if (index != set.pieces.lastIndex) Hairline()
            }
        }

        SourceButton(set.sourceUrl, meta.source)
    }
}

@Composable
fun MaterialDetailScreen(repo: WikiRepository, id: String, meta: WikiMeta, onBack: () -> Unit) {
    val m = remember(repo, id) { repo.getMaterial(id) }
    if (m == null) {
        MissingWikiDetail(onBack)
        return
    }
    DetailScaffold("材料详情", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WikiIcon(
                path = m.icon,
                width = 54.dp,
                height = 54.dp,
                placeholderText = m.name,
                shape = RoundedCornerShape(12.dp),
                fit = true,
                contentDescription = m.name
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    listOf(m.matType.ifEmpty { "材料" }, rarityWord(m.rarity)).joinToString(" · "),
                    color = TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(m.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        InfoRow("类型", m.matType.ifEmpty { "—" })
        InfoRow("稀有度", rarityWord(m.rarity))
        InfoRow("实装版本", m.version.ifEmpty { "—" }, divider = false)

        TextSection("用途描述", m.description.ifEmpty { "—" })
        if (m.notes.isNotEmpty()) TextSection("介绍", m.notes)
        TextSection("获取方式", m.obtain.ifEmpty { "—" })

        SourceButton(m.sourceUrl, meta.source)
    }
}

// ---------- 星魂 ----------

@Composable
private fun EidolonSection(eidolons: List<WikiEidolon>) {
    if (eidolons.isEmpty()) return
    Spacer(Modifier.height(22.dp))
    SectionTitle("星魂")
    Spacer(Modifier.height(8.dp))
    var selected by remember(eidolons) { mutableStateOf(0) }
    val cur = eidolons[selected.coerceIn(0, eidolons.lastIndex)]
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        eidolons.forEachIndexed { i, e ->
            val active = i == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { selected = i }
                    .padding(2.dp)
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .then(if (active) Modifier.border(2.dp, Accent, RoundedCornerShape(10.dp)) else Modifier)
                        .padding(2.dp)
                ) {
                    WikiIcon(
                        path = e.icon,
                        width = 44.dp,
                        height = 44.dp,
                        placeholderText = "${e.idx}",
                        shape = RoundedCornerShape(8.dp),
                        contentDescription = "星魂 ${e.idx} ${e.name}"
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "【${e.idx}】",
                    color = if (active) Accent else TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AppSurfaceHi)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text("【${cur.idx}】${cur.name}", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (cur.description.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(cur.description, color = TextSecondary, fontSize = 12.sp, lineHeight = 19.sp)
        }
    }
}

// ---------- 配装推荐（BWIKI 流派 + 米游社 整合） ----------

@Composable
private fun CharacterLoadoutSection(
    builds: List<WikiBuild>,
    loadout: WikiLoadout?,
    meta: WikiMeta,
    equipmentIcon: (String) -> String,
    characterIcon: (String) -> String,
    onOpenLightCone: (String) -> Unit
) {
    val hasBuilds = builds.isNotEmpty()
    val mys = loadout
    val hasMys = mys != null && (mys.lightcones.isNotEmpty() || mys.relics.isNotEmpty() || mys.teams.isNotEmpty())
    if (!hasBuilds && !hasMys) {
        Spacer(Modifier.height(24.dp))
        SectionTitle("配装推荐")
        Spacer(Modifier.height(6.dp))
        Text("该角色暂无配装推荐数据。", color = TextSecondary, fontSize = 13.sp)
        return
    }
    var selected by remember(builds) { mutableStateOf(0) }
    val build = builds.getOrNull(selected)
    val merged = remember(build, mys) {
        mergeLightCones(build, mys) { equipmentIcon(it) }
    }
    val mysHasLc = mys != null && mys.lightcones.isNotEmpty()

    Spacer(Modifier.height(24.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("配装推荐", Modifier.weight(1f))
        Text(
            when {
                hasBuilds && hasMys -> "BWIKI + 米游社"
                hasBuilds -> "来自 BWIKI 角色攻略"
                else -> "来自米游社 · 开拓者笔记"
            },
            color = Dim, fontSize = 11.sp
        )
    }
    if (builds.size > 1) {
        Spacer(Modifier.height(2.dp))
        FilterRow(builds.map { it.buildName }, build?.buildName.orEmpty()) { name ->
            selected = builds.indexOfFirst { it.buildName == name }.coerceAtLeast(0)
        }
    } else if (hasBuilds && build != null) {
        Spacer(Modifier.height(6.dp))
        Text("流派：${build.buildName}（BWIKI）", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }

    // ---- 推荐光锥 ----
    if (merged.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Text("推荐${meta.equipLabel}", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (hasBuilds && mysHasLc) {
            Spacer(Modifier.height(2.dp))
            Text(
                "按 BWIKI 流派顺序整合，同名光锥合并米游社推荐度，米游社独有项排在末尾",
                color = Dim, fontSize = 11.sp, lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        merged.forEachIndexed { idx, item ->
            UnifiedLightConeCard(
                item = item,
                rank = if (hasBuilds) null else idx + 1,
                showMysBadge = hasBuilds && mysHasLc,
                onClick = { onOpenLightCone(item.names.firstOrNull().orEmpty()) }
            )
        }
    }

    // ---- 推荐遗器与词条 ----
    val bwikiHasRelics = build != null && (build.relics.isNotEmpty() || build.stats.isNotEmpty())
    val mysHasRelics = mys != null && mys.relics.isNotEmpty()
    if (bwikiHasRelics || mysHasRelics) {
        Spacer(Modifier.height(18.dp))
        Text("推荐${meta.setLabel}与词条", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (bwikiHasRelics && build != null) {
            if (mysHasRelics) {
                Spacer(Modifier.height(4.dp))
                SourceTag("BWIKI 流派 · ${build.buildName}")
            }
            BwikiRelicBlock(build)
        }
        if (mysHasRelics && mys != null) {
            if (bwikiHasRelics) {
                Spacer(Modifier.height(10.dp))
                SourceTag("米游社 · 通用推荐")
            }
            MysRelicBlocks(mys.relics)
        }
    }

    // ---- 配队推荐（米游社） ----
    if (mys != null && mys.teams.isNotEmpty()) {
        MysTeamsSection(mys.teams, characterIcon)
    }

    // ---- 来源链接 ----
    val uriHandler = LocalUriHandler.current
    val links = ArrayList<Pair<String, String>>()
    if (build != null && build.sourceUrl.isNotBlank()) links += "查看 BWIKI 攻略原文" to build.sourceUrl
    if (mys != null && mys.sourceUrl.isNotBlank()) links += "查看米游社原页面" to mys.sourceUrl
    if (links.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            links.forEach { (label, url) ->
                Text(
                    "$label ›",
                    color = Accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { runCatching { uriHandler.openUri(url) } }
                )
            }
        }
    }
}

@Composable
private fun SourceTag(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(AppSurfaceHi)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun UnifiedLightConeCard(
    item: UnifiedLightCone,
    rank: Int?,
    showMysBadge: Boolean,
    onClick: () -> Unit
) {
    var expanded by remember(item) { mutableStateOf(false) }
    val head = item.bwikiTag == "毕业"
    val highlight = head || (item.bwikiTag.isEmpty() && item.mysRating >= 5)
    val tag = item.bwikiTag.ifEmpty { if (showMysBadge && item.mysRating > 0) "米游社" else "" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) AccentSoft else AppSurfaceHi)
            .then(if (highlight) Modifier.border(1.dp, Accent.copy(alpha = 0.22f), RoundedCornerShape(10.dp)) else Modifier)
            .clickable(enabled = item.reason.isNotEmpty()) { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (rank != null) {
                Text(
                    "$rank",
                    color = if (item.mysRating >= 5) Accent else TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(18.dp)
                )
            }
            WikiIcon(
                path = item.icon,
                width = 32.dp,
                height = 44.dp,
                placeholderText = item.names.firstOrNull().orEmpty(),
                shape = RoundedCornerShape(5.dp),
                fit = true,
                contentDescription = item.names.firstOrNull()
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tag.isNotEmpty()) {
                        LightConeTag(tag)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        item.names.joinToString(" / "),
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (item.mysRating > 0 || item.stats.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.mysRating > 0) {
                            Text("★".repeat(item.mysRating.coerceIn(1, 5)), color = Gold, fontSize = 11.sp)
                            if (item.stats.isNotEmpty()) Spacer(Modifier.width(6.dp))
                        }
                        if (item.stats.isNotEmpty()) {
                            Text(item.stats.replace(" ", " · "), color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
                if (item.summary.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(item.summary, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
            Spacer(Modifier.width(6.dp))
            Icon(AppIcons.Chevron, contentDescription = "查看光锥", tint = Dim, modifier = Modifier.size(16.dp))
        }
        if (item.reason.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                item.reason,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.reason.length > 44) {
                Spacer(Modifier.height(3.dp))
                Text(if (expanded) "收起理由" else "展开理由", color = Accent, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun BwikiRelicBlock(build: WikiBuild) {
    if (build.relics.isNotEmpty()) {
        val types = build.relics.map { it.type }.distinct()
        types.forEach { type ->
            Spacer(Modifier.height(6.dp))
            Text(type.ifEmpty { "套装" }, color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            build.relics.filter { it.type == type }.forEach { r ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        listOf(r.name, r.count).filter { it.isNotEmpty() }.joinToString(" · "),
                        color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium
                    )
                    if (r.desc.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(r.desc, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
    if (build.stats.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        val order = listOf("躯干", "脚部", "位面球", "连结绳", "副词条")
        val keys = order.filter { build.stats[it].orEmpty().isNotEmpty() } +
            build.stats.keys.filter { it !in order }
        keys.forEachIndexed { i, k ->
            InfoRow(k, build.stats[k].orEmpty(), divider = i != keys.lastIndex)
        }
    }
}

@Composable
private fun MysRelicBlocks(relics: List<WikiRelicLoadout>) {
    relics.forEachIndexed { idx, r ->
        if (relics.size > 1) {
            Spacer(Modifier.height(8.dp))
            Text("方案 ${idx + 1}", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AppSurfaceHi)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (r.tunnel.isNotEmpty()) MysRelicLine("隧洞遗器", r.tunnel)
            if (r.planet.isNotEmpty()) MysRelicLine("位面饰品", r.planet)
            if (r.rating > 0) MysRelicLine("推荐指数", "★".repeat(r.rating.coerceIn(1, 5)))
            if (r.main.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Text("主词条", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(64.dp))
                    Column(Modifier.weight(1f)) {
                        r.main.forEach { Text(it, color = TextPrimary, fontSize = 13.sp, lineHeight = 20.sp) }
                    }
                }
            }
            if (r.sub.isNotEmpty()) MysRelicLine("副词条", r.sub)
        }
    }
}

@Composable
private fun MysTeamsSection(teams: List<com.gameshelper.app.wiki.WikiTeam>, characterIcon: (String) -> String) {
    Spacer(Modifier.height(18.dp))
    Text("配队推荐", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(2.dp))
    teams.forEach { team ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AppSurfaceHi)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(team.role.ifEmpty { "队友" }, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                team.members.forEach { m ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color.White)
                            .padding(start = 3.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WikiIcon(
                            path = characterIcon(m),
                            width = 24.dp,
                            height = 24.dp,
                            placeholderText = m,
                            shape = RoundedCornerShape(6.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(m, color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MysRelicLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(64.dp))
        Text(value, color = TextPrimary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun LightConeTag(tag: String) {
    val graduate = tag == "毕业"
    val soft = tag == "可选" || tag == "米游社"
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                when {
                    graduate -> Accent
                    soft -> Color(0xFFDCF2EE)
                    else -> AppBorder
                }
            )
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            tag,
            color = when {
                graduate -> Color.White
                soft -> Accent
                else -> TextSecondary
            },
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// ---------- 共用小件 ----------

private fun rarityWord(rarity: Int): String = if (rarity > 0) "$rarity 星" else "—"

@Composable
private fun DetailScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar(title, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .pagePadding()
                .padding(top = 4.dp, bottom = 28.dp),
            content = content
        )
    }
}

@Composable
private fun TextSection(label: String, body: String) {
    Spacer(Modifier.height(22.dp))
    SectionTitle(label)
    Spacer(Modifier.height(6.dp))
    Text(body, color = TextPrimary, fontSize = 14.sp, lineHeight = 21.sp)
}

@Composable
private fun SourceButton(url: String, source: String) {
    val uriHandler = LocalUriHandler.current
    Spacer(Modifier.height(28.dp))
    Button(
        onClick = { runCatching { uriHandler.openUri(url) } },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.White)
    ) {
        Icon(AppIcons.Open, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("打开原页面 · ${source.take(18)}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun MissingWikiDetail(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(AppBg)) {
        ScreenTopBar("条目不存在", onBack = onBack)
        Column(Modifier.pagePadding().padding(top = 16.dp)) {
            EmptyStateCard(title = "没有找到这个条目", hint = "当前数据包可能不包含它，试试更新数据包或返回列表。")
        }
    }
}
